package com.kxxin.mini_wallet_api.controller;

import com.kxxin.mini_wallet_api.dto.CreateTransferRequest;
import com.kxxin.mini_wallet_api.dto.TransferResponse;
import com.kxxin.mini_wallet_api.service.TransferService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<TransferResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 255) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {
        TransferResponse transfer;
        try {
            transfer = transferService.transfer(request, idempotencyKey);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request with the same key inserted first and this one was rolled
            // back. The catch must sit outside transfer()'s transaction, which is now
            // rollback-only, so the winner is read back in a fresh transaction.
            transfer = transferService.replay(idempotencyKey, request).orElseThrow(() -> ex);
        }
        return ResponseEntity.created(URI.create("/transfers/" + transfer.id())).body(transfer);
    }
}
