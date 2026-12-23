package com.mori.membership;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.common.AppException;
import com.mori.common.RateLimiter;
import com.mori.membership.MembershipDtos.CardDto;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.security.HashUtil;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class MembershipServiceTest {

    private static final String NUMBER = "4000000000000001";

    private final MembershipCardRepository cards = mock(MembershipCardRepository.class);
    private final CardTransactionRepository transactions = mock(CardTransactionRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final MembershipService service = new MembershipService(cards, transactions, encoder,
            mock(RateLimiter.class), notifications, mock(JdbcTemplate.class));

    private final UUID userId = UUID.randomUUID();
    private MembershipCard card;

    @BeforeEach
    void setUp() {
        card = new MembershipCard();
        card.setId(UUID.randomUUID());
        card.setLast4("0001");
        card.setPinHash("hash");
        card.setBalance(new BigDecimal("10.00"));
        card.setStatus(CardStatus.ACTIVE);

        when(cards.findByCardHash(HashUtil.sha256Hex(NUMBER))).thenReturn(Optional.of(card));
        when(cards.findByIdForUpdate(card.getId())).thenReturn(Optional.of(card));
        when(cards.save(any())).thenAnswer(i -> i.getArgument(0));
        when(transactions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.matches("1234", "hash")).thenReturn(true);
    }

    @Test
    void firstLinkedCardBecomesDefault() {
        CardDto dto = service.link(userId, "4000 0000 0000 0001", "1234");

        assertEquals(userId, card.getUserId());
        assertTrue(dto.defaultCard());
        verify(notifications).create(eq(userId), eq(NotificationCategory.MEMBERSHIP), anyString(), anyString(), anyString());
    }

    @Test
    void wrongPinIsRejectedWithGenericError() {
        AppException ex = assertThrows(AppException.class, () -> service.link(userId, NUMBER, "9999"));
        assertEquals("CARD_NOT_FOUND_OR_PIN_INVALID", ex.getCode());
        assertNull(card.getUserId());
    }

    @Test
    void unknownCardGetsTheSameGenericError() {
        AppException ex = assertThrows(AppException.class, () -> service.link(userId, "4000000000009999", "1234"));
        assertEquals("CARD_NOT_FOUND_OR_PIN_INVALID", ex.getCode());
    }

    @Test
    void cardLinkedToSomeoneElseCannotBeLinked() {
        card.setUserId(UUID.randomUUID());
        AppException ex = assertThrows(AppException.class, () -> service.link(userId, NUMBER, "1234"));
        assertEquals("CARD_LINKED_TO_ANOTHER_ACCOUNT", ex.getCode());
    }

    @Test
    void blockedCardCannotBeLinked() {
        card.setStatus(CardStatus.BLOCKED);
        AppException ex = assertThrows(AppException.class, () -> service.link(userId, NUMBER, "1234"));
        assertEquals("CARD_BLOCKED", ex.getCode());
    }

    @Test
    void debitReducesBalanceAndWritesLedgerRow() {
        card.setUserId(userId);
        UUID orderId = UUID.randomUUID();

        CardTransaction tx = service.debitForOrder(userId, card.getId(), orderId, new BigDecimal("3.50"));

        assertEquals(new BigDecimal("6.50"), card.getBalance());
        assertEquals(new BigDecimal("-3.50"), tx.getAmount());
        assertEquals(new BigDecimal("6.50"), tx.getBalanceAfter());
        assertEquals(CardTxType.PAYMENT, tx.getType());
    }

    @Test
    void debitFailsWithoutChangingBalanceWhenFundsAreShort() {
        card.setUserId(userId);
        AppException ex = assertThrows(AppException.class,
                () -> service.debitForOrder(userId, card.getId(), UUID.randomUUID(), new BigDecimal("10.01")));
        assertEquals("INSUFFICIENT_CARD_BALANCE", ex.getCode());
        assertEquals(new BigDecimal("10.00"), card.getBalance());
    }

    @Test
    void cannotSpendSomeoneElsesCard() {
        card.setUserId(UUID.randomUUID());
        AppException ex = assertThrows(AppException.class,
                () -> service.debitForOrder(userId, card.getId(), UUID.randomUUID(), BigDecimal.ONE));
        assertEquals("CARD_NOT_FOUND", ex.getCode());
    }

    @Test
    void inactiveCardCannotPay() {
        card.setUserId(userId);
        card.setStatus(CardStatus.INACTIVE);
        AppException ex = assertThrows(AppException.class,
                () -> service.debitForOrder(userId, card.getId(), UUID.randomUUID(), BigDecimal.ONE));
        assertEquals("CARD_NOT_ACTIVE", ex.getCode());
    }

    @Test
    void refundReturnsTheChargedAmountOnce() {
        card.setUserId(userId);
        UUID orderId = UUID.randomUUID();
        CardTransaction paid = new CardTransaction();
        paid.setCardId(card.getId());
        paid.setType(CardTxType.PAYMENT);
        paid.setAmount(new BigDecimal("-3.50"));
        when(transactions.findByOrderIdAndType(orderId, CardTxType.PAYMENT)).thenReturn(Optional.of(paid));
        when(transactions.existsByOrderIdAndType(orderId, CardTxType.REFUND)).thenReturn(false);

        service.refundOrderPayment(orderId, userId);

        assertEquals(new BigDecimal("13.50"), card.getBalance());
        verify(notifications).create(eq(userId), eq(NotificationCategory.MEMBERSHIP), anyString(), anyString(), anyString());
    }

    @Test
    void refundIsSkippedWhenAlreadyRefunded() {
        UUID orderId = UUID.randomUUID();
        CardTransaction paid = new CardTransaction();
        paid.setCardId(card.getId());
        paid.setAmount(new BigDecimal("-3.50"));
        when(transactions.findByOrderIdAndType(orderId, CardTxType.PAYMENT)).thenReturn(Optional.of(paid));
        when(transactions.existsByOrderIdAndType(orderId, CardTxType.REFUND)).thenReturn(true);

        service.refundOrderPayment(orderId, userId);

        assertEquals(new BigDecimal("10.00"), card.getBalance());
        assertFalse(card.isDefaultCard());
    }
}
