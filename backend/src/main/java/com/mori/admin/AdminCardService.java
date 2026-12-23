package com.mori.admin;

import com.mori.admin.AdminDtos.AdminCardDto;
import com.mori.admin.AdminDtos.CardAdjustRequest;
import com.mori.admin.AdminDtos.CardStatusRequest;
import com.mori.admin.AdminDtos.IssueCardRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.common.PageResponse;
import com.mori.membership.CardStatus;
import com.mori.membership.CardTransaction;
import com.mori.membership.CardTransactionRepository;
import com.mori.membership.CardTxType;
import com.mori.membership.MembershipCard;
import com.mori.membership.MembershipCardRepository;
import com.mori.membership.MembershipDtos.CardTransactionDto;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.security.HashUtil;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issuing cards, changing their status and correcting balances. Every change is audited. */
@Service
public class AdminCardService {

    private final MembershipCardRepository cards;
    private final CardTransactionRepository transactions;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;
    private final AuditService audit;

    public AdminCardService(MembershipCardRepository cards, CardTransactionRepository transactions,
                            PasswordEncoder passwordEncoder, NotificationService notifications, AuditService audit) {
        this.cards = cards;
        this.transactions = transactions;
        this.passwordEncoder = passwordEncoder;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional
    public AdminCardDto issue(UUID actor, IssueCardRequest req) {
        String hash = HashUtil.sha256Hex(req.cardNumber());
        if (cards.findByCardHash(hash).isPresent()) {
            throw AppException.conflict("CARD_EXISTS", "A card with this number already exists");
        }
        MembershipCard card = new MembershipCard();
        card.setCardHash(hash);
        card.setLast4(req.cardNumber().substring(req.cardNumber().length() - 4));
        card.setPinHash(passwordEncoder.encode(req.pin()));
        card.setBalance(req.initialBalance());
        card = cards.saveAndFlush(card);
        if (req.initialBalance().signum() > 0) {
            record(card, CardTxType.TOPUP, req.initialBalance(), "Initial balance", actor);
        }
        audit.record(actor, "CARD_ISSUE", "MembershipCard", card.getId(), null, audit.snapshot(card));
        return dto(card);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminCardDto> search(String last4, CardStatus status, Boolean linked, int page, int size) {
        Specification<MembershipCard> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (last4 != null && !last4.isBlank()) {
                ps.add(cb.equal(root.get("last4"), last4.trim()));
            }
            if (status != null) {
                ps.add(cb.equal(root.get("status"), status));
            }
            if (linked != null) {
                ps.add(linked ? cb.isNotNull(root.get("userId")) : cb.isNull(root.get("userId")));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        var result = cards.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, AdminCardService::dto);
    }

    @Transactional
    public AdminCardDto setStatus(UUID actor, UUID id, CardStatusRequest req) {
        MembershipCard card = lock(id);
        Map<String, Object> before = audit.snapshot(card);
        card.setStatus(req.status());
        card = cards.save(card);
        audit.record(actor, "CARD_STATUS", "MembershipCard", id, before, audit.snapshot(card));
        return dto(card);
    }

    /** TOPUP adds funds; ADJUSTMENT applies a signed correction. The balance can never become negative. */
    @Transactional
    public AdminCardDto adjust(UUID actor, UUID id, CardAdjustRequest req) {
        if (req.type() != CardTxType.TOPUP && req.type() != CardTxType.ADJUSTMENT) {
            throw AppException.badRequest("INVALID_TYPE", "Only TOPUP and ADJUSTMENT are allowed here");
        }
        if (req.amount().signum() == 0 || (req.type() == CardTxType.TOPUP && req.amount().signum() < 0)) {
            throw AppException.badRequest("INVALID_AMOUNT", "A top-up must be positive and an adjustment cannot be zero");
        }
        MembershipCard card = lock(id);
        BigDecimal before = card.getBalance();
        BigDecimal after = before.add(req.amount());
        if (after.signum() < 0) {
            throw AppException.conflict("INSUFFICIENT_CARD_BALANCE", "The adjustment would make the balance negative");
        }
        card.setBalance(after);
        card = cards.save(card);
        record(card, req.type(), req.amount(), req.note(), actor);
        audit.record(actor, "CARD_" + req.type().name(), "MembershipCard", id, Map.of("balance", before),
                Map.of("balance", after, "amount", req.amount(), "note", String.valueOf(req.note())));
        if (card.getUserId() != null) {
            notifications.create(card.getUserId(), NotificationCategory.MEMBERSHIP, "Card balance updated",
                    "The balance of your card ending " + card.getLast4() + " is now " + after + ".",
                    "mori://membership");
        }
        return dto(card);
    }

    @Transactional(readOnly = true)
    public List<CardTransactionDto> transactions(UUID id, int page, int size) {
        if (!cards.existsById(id)) {
            throw AppException.notFound("CARD_NOT_FOUND", "Card not found");
        }
        return transactions.findByCardIdOrderByCreatedAtDesc(id,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                .stream().map(CardTransactionDto::from).toList();
    }

    private MembershipCard lock(UUID id) {
        return cards.findByIdForUpdate(id).orElseThrow(() -> AppException.notFound("CARD_NOT_FOUND", "Card not found"));
    }

    private void record(MembershipCard card, CardTxType type, BigDecimal amount, String note, UUID actor) {
        CardTransaction tx = new CardTransaction();
        tx.setCardId(card.getId());
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(card.getBalance());
        tx.setNote(note);
        tx.setCreatedBy(actor);
        transactions.save(tx);
    }

    private static AdminCardDto dto(MembershipCard c) {
        return new AdminCardDto(c.getId(), c.getLast4(), c.getStatus(), c.getBalance(), c.getUserId(),
                c.getLinkedAt(), c.getCreatedAt());
    }
}
