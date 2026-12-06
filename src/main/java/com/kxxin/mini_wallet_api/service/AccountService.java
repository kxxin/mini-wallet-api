package com.kxxin.mini_wallet_api.service;

import com.kxxin.mini_wallet_api.dto.AccountResponse;
import com.kxxin.mini_wallet_api.dto.CreateAccountRequest;
import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.exception.AccountNotFoundException;
import com.kxxin.mini_wallet_api.repository.AccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    public AccountResponse create(CreateAccountRequest request) {
        Account saved = accounts.save(new Account(request.ownerName(), request.initialBalance()));
        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public AccountResponse getById(Long id) {
        return accounts.findById(id)
                .map(AccountResponse::from)
                .orElseThrow(() -> new AccountNotFoundException(id));
    }
}
