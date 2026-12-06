package com.kxxin.mini_wallet_api.dto;

import com.kxxin.mini_wallet_api.entity.Account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponse(Long id, String ownerName, BigDecimal balance, Instant createdAt) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getOwnerName(),
                account.getBalance(), account.getCreatedAt());
    }
}
