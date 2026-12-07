package com.kxxin.mini_wallet_api.exception;

public class SameAccountTransferException extends RuntimeException {

    public SameAccountTransferException(Long accountId) {
        super("Cannot transfer from account " + accountId + " to itself");
    }
}
