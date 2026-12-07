package com.kxxin.mini_wallet_api.dto;

import com.kxxin.mini_wallet_api.entity.Transfer;
import com.kxxin.mini_wallet_api.entity.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferResponse(Long id, Long fromAccountId, Long toAccountId, BigDecimal amount,
                               TransferStatus status, Instant createdAt) {

    public static TransferResponse from(Transfer transfer) {
        return new TransferResponse(transfer.getId(), transfer.getFromAccountId(), transfer.getToAccountId(),
                transfer.getAmount(), transfer.getStatus(), transfer.getCreatedAt());
    }
}
