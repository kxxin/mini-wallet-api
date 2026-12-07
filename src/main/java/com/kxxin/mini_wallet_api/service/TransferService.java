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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class TransferService {

    private final AccountRepository accounts;
    private final TransferRepository transfers;

    public TransferService(AccountRepository accounts, TransferRepository transfers) {
        this.accounts = accounts;
        this.transfers = transfers;
    }

    @Transactional
    public TransferResponse transfer(CreateTransferRequest request, String idempotencyKey) {
        // 1. Repeated key: return the first result, move no money
        //    (409 if the key was used for a different transfer).
        var existing = transfers.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        Long fromId = request.fromAccountId();
        Long toId = request.toAccountId();

        // 2. Same account.
        if (fromId.equals(toId)) {
            throw new SameAccountTransferException(fromId);
        }

        // 3. Both accounts must exist. Lock in ascending id order so two opposite
        //    transfers between the same pair cannot deadlock.
        Account from;
        Account to;
        if (fromId < toId) {
            from = lock(fromId);
            to = lock(toId);
        } else {
            to = lock(toId);
            from = lock(fromId);
        }

        // 1 again: a concurrent request with the same key may have committed while we
        //    waited for the locks. Its row is visible now, so replay it instead of
        //    re-checking the (already debited) balance or hitting the unique key.
        existing = transfers.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        // 4. Insufficient balance: throw before touching any balance.
        if (from.getBalance().compareTo(request.amount()) < 0) {
            throw new InsufficientFundsException(fromId);
        }

        // 5. Debit, credit, record.
        from.setBalance(from.getBalance().subtract(request.amount()));
        to.setBalance(to.getBalance().add(request.amount()));
        Transfer saved = transfers.save(
                new Transfer(fromId, toId, request.amount(), idempotencyKey, TransferStatus.COMPLETED));
        return TransferResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> listForAccount(Long accountId) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }
        return transfers.findAllByAccountNewestFirst(accountId).stream()
                .map(TransferResponse::from)
                .toList();
    }

    /**
     * The stored transfer for this key, if any, checked against the request the same way
     * as in {@link #transfer}. Used after a unique-key violation, outside its transaction.
     */
    @Transactional(readOnly = true)
    public Optional<TransferResponse> replay(String idempotencyKey, CreateTransferRequest request) {
        return transfers.findByIdempotencyKey(idempotencyKey).map(existing -> replay(existing, request));
    }

    private static TransferResponse replay(Transfer existing, CreateTransferRequest request) {
        boolean sameRequest = existing.getFromAccountId().equals(request.fromAccountId())
                && existing.getToAccountId().equals(request.toAccountId())
                && existing.getAmount().compareTo(request.amount()) == 0; // 30 == 30.00
        if (!sameRequest) {
            throw new IdempotencyKeyConflictException(existing.getIdempotencyKey());
        }
        return TransferResponse.from(existing);
    }

    private Account lock(Long id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new AccountNotFoundException(id));
    }
}
