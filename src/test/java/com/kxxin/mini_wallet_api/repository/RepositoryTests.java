package com.kxxin.mini_wallet_api.repository;

import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.entity.Transfer;
import com.kxxin.mini_wallet_api.entity.TransferStatus;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class RepositoryTests {

    private final AccountRepository accounts;
    private final TransferRepository transfers;

    @Autowired
    RepositoryTests(AccountRepository accounts, TransferRepository transfers) {
        this.accounts = accounts;
        this.transfers = transfers;
    }

    @Test
    void savesAccountWithIdAndCreatedAt() {
        Account saved = accounts.saveAndFlush(new Account("Alice", new BigDecimal("100.50")));

        Account found = accounts.findById(saved.getId()).orElseThrow();
        assertThat(found.getOwnerName()).isEqualTo("Alice");
        assertThat(found.getBalance()).isEqualByComparingTo("100.50");
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectsBlankOwnerName() {
        assertThatThrownBy(() -> accounts.saveAndFlush(new Account(" ", BigDecimal.ZERO)))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void findsTransferByIdempotencyKey() {
        transfers.saveAndFlush(new Transfer(1L, 2L, new BigDecimal("25.00"), "key-1", TransferStatus.COMPLETED));

        assertThat(transfers.findByIdempotencyKey("key-1"))
                .hasValueSatisfying(t -> {
                    assertThat(t.getAmount()).isEqualByComparingTo("25.00");
                    assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
                    assertThat(t.getCreatedAt()).isNotNull();
                });
        assertThat(transfers.findByIdempotencyKey("missing")).isEmpty();
    }

    @Test
    void rejectsDuplicateIdempotencyKey() {
        transfers.saveAndFlush(new Transfer(1L, 2L, new BigDecimal("10.00"), "dup", TransferStatus.COMPLETED));

        assertThatThrownBy(() -> transfers.saveAndFlush(
                new Transfer(1L, 2L, new BigDecimal("10.00"), "dup", TransferStatus.COMPLETED)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
