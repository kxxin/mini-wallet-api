package com.kxxin.mini_wallet_api.repository;

import com.kxxin.mini_wallet_api.entity.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    /** Transfers where the account is sender or receiver, newest first (id breaks createdAt ties). */
    @Query("""
            select t from Transfer t
            where t.fromAccountId = :accountId or t.toAccountId = :accountId
            order by t.createdAt desc, t.id desc
            """)
    List<Transfer> findAllByAccountNewestFirst(@Param("accountId") Long accountId);
}
