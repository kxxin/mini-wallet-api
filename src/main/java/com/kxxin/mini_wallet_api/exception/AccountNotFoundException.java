package com.kxxin.mini_wallet_api.exception;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(Long id) {
        super("Account " + id + " not found");
    }
}
