package com.mori.membership;

import com.mori.common.AppException;
import com.mori.common.RateLimiter;
import com.mori.membership.MembershipDtos.CardDto;
import com.mori.membership.MembershipDtos.CardTransactionDto;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.security.HashUtil;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MembershipService {

    private static final String BAD_CARD = "Card number or PIN is incorrect";

    private final MembershipCardRepository cards;
    private final CardTransactionRepository transactions;
    private final PasswordEncoder passwordEncoder;
    private final RateLimiter rateLimiter;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;

    public MembershipService(MembershipCardRepository cards, CardTransactionRepository transactions,
                             PasswordEncoder passwordEncoder, RateLimiter rateLimiter,
                             NotificationService notifications, JdbcTemplate jdbc) {
        this.cards = cards;
        this.transactions = transactions;
        this.passwordEncoder = passwordEncoder;
        this.rateLimiter = rateLimiter;
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    /** Links an issued card to the customer after checking number and PIN. Attempts are rate limited. */
    @Transactional
    public CardDto link(UUID userId, String rawCardNumber, String pin) {
        rateLimiter.hit("card-link:" + userId, 5, Duration.ofHours(1), "CARD_LINK_RATE_LIMITED");
        String number = rawCardNumber.replaceAll("[\\s-]", "");
        if (!number.matches("\\d{12,19}")) {
            throw AppException.badRequest("INVALID_CARD_NUMBER", "Enter a valid card number");
        }
        MembershipCard found = cards.findByCardHash(HashUtil.sha256Hex(number)).orElse(null);
        if (found == null) {
            passwordEncoder.encode(pin); // keep timing similar whether or not the card exists
            throw AppException.badRequest("CARD_NOT_FOUND_OR_PIN_INVALID", BAD_CARD);
        }
        MembershipCard card = cards.findByIdForUpdate(found.getId()).orElseThrow();
        if (card.getPinHash() == null || !passwordEncoder.matches(pin, card.getPinHash())) {
            throw AppException.badRequest("CARD_NOT_FOUND_OR_PIN_INVALID", BAD_CARD);
        }
        if (userId.equals(card.getUserId())) {
            throw AppException.conflict("CARD_ALREADY_LINKED", "This card is already linked to your account");
        }
        if (card.getUserId() != null) {
            throw AppException.conflict("CARD_LINKED_TO_ANOTHER_ACCOUNT",
                    "This card is linked to another account");
        }
        if (card.getStatus() == CardStatus.BLOCKED) {
            throw AppException.forbidden("CARD_BLOCKED", "This card has been blocked. Contact support.");
        }
        boolean first = cards.findByUserIdOrderByDefaultCardDescLinkedAtAsc(userId).isEmpty();
        card.setUserId(userId);
        card.setLinkedAt(Instant.now());
        card.setDefaultCard(first);
        card = cards.save(card);
        notifications.create(userId, NotificationCategory.MEMBERSHIP, "Card linked",
                "Your MORI card ending " + card.getLast4() + " is now linked.", "mori://membership");
        return CardDto.from(card);
    }

    @Transactional(readOnly = true)
    public List<CardDto> list(UUID userId) {
        return cards.findByUserIdOrderByDefaultCardDescLinkedAtAsc(userId).stream().map(CardDto::from).toList();
    }

    @Transactional(readOnly = true)
    public CardDto defaultCard(UUID userId) {
        return cards.findByUserIdAndDefaultCardTrue(userId).map(CardDto::from).orElse(null);
    }

    @Transactional
    public CardDto setDefault(UUID userId, UUID cardId) {
        MembershipCard target = owned(userId, cardId);
        List<MembershipCard> mine = cards.findByUserIdOrderByDefaultCardDescLinkedAtAsc(userId);
        // Clear first, then set, so the "one default per user" unique index is never violated mid-way.
        mine.stream().filter(c -> c.isDefaultCard() && !c.getId().equals(cardId)).forEach(c -> c.setDefaultCard(false));
        cards.saveAllAndFlush(mine);
        target.setDefaultCard(true);
        return CardDto.from(cards.save(target));
    }

    /** Unlinking keeps the card and its balance; it can be linked again with number and PIN. */
    @Transactional
    public void unlink(UUID userId, UUID cardId) {
        MembershipCard card = owned(userId, cardId);
        boolean wasDefault = card.isDefaultCard();
        card.setUserId(null);
        card.setDefaultCard(false);
        card.setLinkedAt(null);
        cards.saveAndFlush(card);
        if (wasDefault) {
            cards.findByUserIdOrderByDefaultCardDescLinkedAtAsc(userId).stream().findFirst().ifPresent(next -> {
                next.setDefaultCard(true);
                cards.save(next);
            });
        }
    }

    @Transactional(readOnly = true)
    public List<CardTransactionDto> history(UUID userId, UUID cardId, int page, int size) {
        owned(userId, cardId);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return transactions.findByCardIdOrderByCreatedAtDesc(cardId, PageRequest.of(Math.max(page, 0), safeSize))
                .stream().map(CardTransactionDto::from).toList();
    }

    /** Charges the order total to a card. Locks the card row; fails without side effects if funds are short. */
    @Transactional
    public CardTransaction debitForOrder(UUID userId, UUID cardIdOrNull, UUID orderId, BigDecimal amount) {
        UUID cardId = cardIdOrNull;
        if (cardId == null) {
            cardId = cards.findByUserIdAndDefaultCardTrue(userId).map(MembershipCard::getId)
                    .orElseThrow(() -> AppException.badRequest("CARD_REQUIRED", "Select a membership card to pay with"));
        }
        MembershipCard card = cards.findByIdForUpdate(cardId)
                .filter(c -> userId.equals(c.getUserId()))
                .orElseThrow(() -> AppException.notFound("CARD_NOT_FOUND", "Card not found"));
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw AppException.forbidden("CARD_NOT_ACTIVE", "This card cannot be used right now");
        }
        if (card.getBalance().compareTo(amount) < 0) {
            throw AppException.conflict("INSUFFICIENT_CARD_BALANCE", "The card balance is too low for this order");
        }
        card.setBalance(card.getBalance().subtract(amount));
        cards.save(card);
        return record(card, CardTxType.PAYMENT, amount.negate(), orderId, "Order payment");
    }

    /** Returns a card payment to the card when its order is cancelled or refunded. Idempotent. */
    @Transactional
    public void refundOrderPayment(UUID orderId, UUID userId) {
        CardTransaction paid = transactions.findByOrderIdAndType(orderId, CardTxType.PAYMENT).orElse(null);
        if (paid == null || transactions.existsByOrderIdAndType(orderId, CardTxType.REFUND)) {
            return;
        }
        MembershipCard card = cards.findByIdForUpdate(paid.getCardId()).orElseThrow();
        BigDecimal amount = paid.getAmount().negate();
        card.setBalance(card.getBalance().add(amount));
        cards.save(card);
        record(card, CardTxType.REFUND, amount, orderId, "Order refund");
        jdbc.update("update payments set status = 'REFUNDED', updated_at = now() "
                + "where order_id = ? and provider = 'membership' and status = 'SUCCESS'", orderId);
        notifications.create(userId, NotificationCategory.MEMBERSHIP, "Card refunded",
                amount + " was returned to your card ending " + card.getLast4() + ".", "mori://membership");
    }

    private CardTransaction record(MembershipCard card, CardTxType type, BigDecimal amount, UUID orderId, String note) {
        CardTransaction tx = new CardTransaction();
        tx.setCardId(card.getId());
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(card.getBalance());
        tx.setOrderId(orderId);
        tx.setNote(note);
        return transactions.save(tx);
    }

    private MembershipCard owned(UUID userId, UUID cardId) {
        return cards.findByIdAndUserId(cardId, userId)
                .orElseThrow(() -> AppException.notFound("CARD_NOT_FOUND", "Card not found"));
    }
}
