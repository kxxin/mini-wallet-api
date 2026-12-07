package com.kxxin.mini_wallet_api.controller;

import com.kxxin.mini_wallet_api.dto.AccountResponse;
import com.kxxin.mini_wallet_api.dto.CreateAccountRequest;
import com.kxxin.mini_wallet_api.dto.TransferResponse;
import com.kxxin.mini_wallet_api.service.AccountService;
import com.kxxin.mini_wallet_api.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/accounts")
public class AccountController {

    private final AccountService accountService;
    private final TransferService transferService;

    public AccountController(AccountService accountService, TransferService transferService) {
        this.accountService = accountService;
        this.transferService = transferService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        AccountResponse created = accountService.create(request);
        return ResponseEntity.created(URI.create("/accounts/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    public AccountResponse get(@PathVariable Long id) {
        return accountService.getById(id);
    }

    @GetMapping("/{id}/transfers")
    public List<TransferResponse> transfers(@PathVariable Long id) {
        return transferService.listForAccount(id);
    }
}
