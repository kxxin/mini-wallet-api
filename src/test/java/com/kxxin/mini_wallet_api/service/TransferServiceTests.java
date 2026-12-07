package com.kxxin.mini_wallet_api.service;

import com.kxxin.mini_wallet_api.dto.CreateTransferRequest;
import com.kxxin.mini_wallet_api.dto.TransferResponse;
import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.entity.Transfer;
import com.kxxin.mini_wallet_api.entity.TransferStatus;
import com.kxxin.mini_wallet_api.exception.AccountNotFoundException;
import com.kxxin.mini_wallet_api.exception.IdempotencyKeyConflictException;
import com.kxxin.mini_wallet_api.exception.InsufficientFundsException;
import com.kxxin.mini_wallet_api.exception.SameAccountTransferException;
import com.kxxin.mini_wallet_api.repository.AccountRepository;
import com.kxxin.mini_wallet_api.repository.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTests {

    private static final String KEY = "key-1";

    @Mock
    private AccountRepository accounts;
    @Mock
    private TransferRepository transfers;

    private TransferService service;
    private Account alice;
    private Account bob;

    @BeforeEach
    void setUp() {
        service = new TransferService(accounts, transfers);
        alice = new Account("Alice", new BigDecimal("100.00"));
        bob = new Account("Bob", new BigDecimal("20.00"));
    }

    @Test
    void repeatedKeyReturnsExistingTransferAndMovesNoMoney() {
        Transfer existing = new Transfer(1L, 2L, new BigDecimal("30.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        TransferResponse result = service.transfer(request(1L, 2L, "30.00"), KEY);

        assertThat(result.amount()).isEqualByComparingTo("30.00");
        assertThat(result.status()).isEqualTo(TransferStatus.COMPLETED);
        verifyNoInteractions(accounts);
        verify(transfers, never()).save(any());
    }

    @Test
    void repeatedKeyWithSameAmountInDifferentScaleIsStillAReplay() {
        Transfer existing = new Transfer(1L, 2L, new BigDecimal("30.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        TransferResponse result = service.transfer(request(1L, 2L, "30"), KEY);

        assertThat(result.amount()).isEqualByComparingTo("30.00");
        verifyNoInteractions(accounts);
        verify(transfers, never()).save(any());
    }

    @Test
    void repeatedKeyWithDifferentAmountIsAConflict() {
        Transfer existing = new Transfer(1L, 2L, new BigDecimal("30.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.transfer(request(1L, 2L, "500.00"), KEY))
                .isInstanceOf(IdempotencyKeyConflictException.class)
                .hasMessage("Idempotency-Key 'key-1' was already used for a different transfer");
        verifyNoInteractions(accounts);
        verify(transfers, never()).save(any());
    }

    @Test
    void repeatedKeyWithDifferentAccountIsAConflict() {
        Transfer existing = new Transfer(1L, 2L, new BigDecimal("30.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.transfer(request(1L, 3L, "30.00"), KEY))
                .isInstanceOf(IdempotencyKeyConflictException.class);
        assertThatThrownBy(() -> service.transfer(request(3L, 2L, "30.00"), KEY))
                .isInstanceOf(IdempotencyKeyConflictException.class);
        verifyNoInteractions(accounts);
        verify(transfers, never()).save(any());
    }

    @Test
    void keyCommittedByConcurrentRequestWithDifferentBodyIsAConflict() {
        Transfer winner = new Transfer(1L, 2L, new BigDecimal("10.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty(), Optional.of(winner));
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(bob));

        assertThatThrownBy(() -> service.transfer(request(1L, 2L, "50.00"), KEY))
                .isInstanceOf(IdempotencyKeyConflictException.class);
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
        assertThat(bob.getBalance()).isEqualByComparingTo("20.00");
        verify(transfers, never()).save(any());
    }

    @Test
    void keyCommittedByConcurrentRequestWhileWaitingForLocksIsReplayed() {
        // Not there at the first check, there after the locks: another request won the race
        // and already spent Bob's balance. Expect its result, not InsufficientFundsException.
        Transfer winner = new Transfer(2L, 1L, new BigDecimal("20.00"), KEY, TransferStatus.COMPLETED);
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty(), Optional.of(winner));
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(bob));
        bob.setBalance(BigDecimal.ZERO);

        TransferResponse result = service.transfer(request(2L, 1L, "20.00"), KEY);

        assertThat(result.amount()).isEqualByComparingTo("20.00");
        assertThat(bob.getBalance()).isEqualByComparingTo("0");
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
        verify(transfers, never()).save(any());
    }

    @Test
    void sameFromAndToAccountIsRejected() {
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(request(1L, 1L, "10.00"), KEY))
                .isInstanceOf(SameAccountTransferException.class);
        verifyNoInteractions(accounts);
        verify(transfers, never()).save(any());
    }

    @Test
    void missingAccountIsRejected() {
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(request(1L, 2L, "10.00"), KEY))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account 2 not found");
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
        verify(transfers, never()).save(any());
    }

    @Test
    void insufficientFundsIsRejectedWithoutChangingBalances() {
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(bob));
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));

        assertThatThrownBy(() -> service.transfer(request(2L, 1L, "20.01"), KEY))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(bob.getBalance()).isEqualByComparingTo("20.00");
        assertThat(alice.getBalance()).isEqualByComparingTo("100.00");
        verify(transfers, never()).save(any());
    }

    @Test
    void validTransferDebitsCreditsAndSavesCompletedTransfer() {
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(bob));
        when(transfers.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        TransferResponse result = service.transfer(request(1L, 2L, "30.50"), KEY);

        assertThat(alice.getBalance()).isEqualByComparingTo("69.50");
        assertThat(bob.getBalance()).isEqualByComparingTo("50.50");
        ArgumentCaptor<Transfer> saved = ArgumentCaptor.forClass(Transfer.class);
        verify(transfers).save(saved.capture());
        assertThat(saved.getValue().getIdempotencyKey()).isEqualTo(KEY);
        assertThat(saved.getValue().getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(result.fromAccountId()).isEqualTo(1L);
        assertThat(result.toAccountId()).isEqualTo(2L);
        assertThat(result.amount()).isEqualByComparingTo("30.50");
        assertThat(result.status()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test
    void transferOfEntireBalanceIsAllowed() {
        when(transfers.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(accounts.findByIdForUpdate(1L)).thenReturn(Optional.of(alice));
        when(accounts.findByIdForUpdate(2L)).thenReturn(Optional.of(bob));
        when(transfers.save(any(Transfer.class))).thenAnswer(inv -> inv.getArgument(0));

        service.transfer(request(1L, 2L, "100.00"), KEY);

        assertThat(alice.getBalance()).isEqualByComparingTo("0.00");
        assertThat(bob.getBalance()).isEqualByComparingTo("120.00");
    }

    private static CreateTransferRequest request(Long from, Long to, String amount) {
        return new CreateTransferRequest(from, to, new BigDecimal(amount));
    }
}
