package com.mori.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mori.admin.AdminDtos.AdminCardDto;
import com.mori.admin.AdminDtos.CardAdjustRequest;
import com.mori.admin.AdminDtos.IssueCardRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.membership.CardStatus;
import com.mori.membership.CardTransactionRepository;
import com.mori.membership.CardTxType;
import com.mori.membership.MembershipCard;
import com.mori.membership.MembershipCardRepository;
import com.mori.notification.NotificationService;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminCardServiceTest {

    private final MembershipCardRepository cards = mock(MembershipCardRepository.class);
    private final CardTransactionRepository transactions = mock(CardTransactionRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AdminCardService service = new AdminCardService(cards, transactions, encoder,
            mock(NotificationService.class), mock(AuditService.class));

    private final UUID actor = UUID.randomUUID();
    private MembershipCard card;

    @BeforeEach
    void setUp() {
        card = new MembershipCard();
        card.setId(UUID.randomUUID());
        card.setLast4("0001");
        card.setBalance(new BigDecimal("10.00"));
        card.setStatus(CardStatus.ACTIVE);
        when(cards.findByIdForUpdate(card.getId())).thenReturn(Optional.of(card));
        when(cards.save(any())).thenAnswer(i -> i.getArgument(0));
        when(cards.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(transactions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(encoder.encode("1234")).thenReturn("hashed-pin");
    }

    @Test
    void issuedCardStartsUnlinkedWithItsOpeningBalance() {
        AdminCardDto dto = service.issue(actor, new IssueCardRequest("4000000000000099", "1234", new BigDecimal("5.00")));

        assertEquals("0099", dto.last4());
        assertEquals(new BigDecimal("5.00"), dto.balance());
        assertEquals(null, dto.userId());
        verify(transactions).save(any());
    }

    @Test
    void zeroBalanceCardWritesNoTopupRow() {
        service.issue(actor, new IssueCardRequest("4000000000000098", "1234", BigDecimal.ZERO));
        verify(transactions, times(0)).save(any());
    }

    @Test
    void duplicateCardNumberIsRejected() {
        when(cards.findByCardHash(any())).thenReturn(Optional.of(card));
        AppException ex = assertThrows(AppException.class,
                () -> service.issue(actor, new IssueCardRequest("4000000000000001", "1234", BigDecimal.TEN)));
        assertEquals("CARD_EXISTS", ex.getCode());
    }

    @Test
    void topupAddsFunds() {
        AdminCardDto dto = service.adjust(actor, card.getId(), new CardAdjustRequest(CardTxType.TOPUP,
                new BigDecimal("5.00"), "cash top-up"));
        assertEquals(new BigDecimal("15.00"), dto.balance());
    }

    @Test
    void negativeTopupIsRejected() {
        AppException ex = assertThrows(AppException.class, () -> service.adjust(actor, card.getId(),
                new CardAdjustRequest(CardTxType.TOPUP, new BigDecimal("-1.00"), null)));
        assertEquals("INVALID_AMOUNT", ex.getCode());
    }

    @Test
    void adjustmentCannotMakeTheBalanceNegative() {
        AppException ex = assertThrows(AppException.class, () -> service.adjust(actor, card.getId(),
                new CardAdjustRequest(CardTxType.ADJUSTMENT, new BigDecimal("-20.00"), "correction")));
        assertEquals("INSUFFICIENT_CARD_BALANCE", ex.getCode());
        assertEquals(new BigDecimal("10.00"), card.getBalance());
    }

    @Test
    void paymentTypeCannotBeUsedForManualAdjustments() {
        AppException ex = assertThrows(AppException.class, () -> service.adjust(actor, card.getId(),
                new CardAdjustRequest(CardTxType.PAYMENT, BigDecimal.ONE, null)));
        assertEquals("INVALID_TYPE", ex.getCode());
    }
}
