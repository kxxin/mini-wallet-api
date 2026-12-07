package com.kxxin.mini_wallet_api.controller;

import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.repository.AccountRepository;
import com.kxxin.mini_wallet_api.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TransferControllerTests {

    private final MockMvc mockMvc;
    private final AccountRepository accounts;
    private final TransferRepository transfers;

    @Autowired
    TransferControllerTests(MockMvc mockMvc, AccountRepository accounts, TransferRepository transfers) {
        this.mockMvc = mockMvc;
        this.accounts = accounts;
        this.transfers = transfers;
    }

    @Test
    void validTransferReturns201AndMovesMoney() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("5.00");

        mockMvc.perform(transfer(from, to, "40.25").header("Idempotency-Key", uniqueKey()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/transfers/")))
                .andExpect(jsonPath("$.id").value(notNullValue()))
                .andExpect(jsonPath("$.fromAccountId").value(from))
                .andExpect(jsonPath("$.toAccountId").value(to))
                .andExpect(jsonPath("$.amount").value(40.25))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.createdAt").value(notNullValue()));

        assertThat(balanceOf(from)).isEqualByComparingTo("59.75");
        assertThat(balanceOf(to)).isEqualByComparingTo("45.25");
    }

    @Test
    void missingIdempotencyKeyReturns400() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("0.00");

        mockMvc.perform(transfer(from, to, "10.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MISSING_HEADER"))
                .andExpect(jsonPath("$.message").value("Required header Idempotency-Key is missing"));

        assertThat(balanceOf(from)).isEqualByComparingTo("100.00");
    }

    @Test
    void blankIdempotencyKeyReturns400() throws Exception {
        mockMvc.perform(transfer(1L, 2L, "10.00").header("Idempotency-Key", "  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(startsWith("Idempotency-Key:")));
    }

    @Test
    void invalidBodyReturns400() throws Exception {
        mockMvc.perform(transfer(1L, 2L, "-5").header("Idempotency-Key", uniqueKey()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(startsWith("amount:")));
    }

    @Test
    void insufficientFundsReturns400AndChangesNothing() throws Exception {
        Long from = newAccount("10.00");
        Long to = newAccount("0.00");

        mockMvc.perform(transfer(from, to, "10.01").header("Idempotency-Key", uniqueKey()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.message").value("Account " + from + " has insufficient funds"));

        assertThat(balanceOf(from)).isEqualByComparingTo("10.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("0.00");
    }

    @Test
    void repeatedKeyReturnsSameTransferAndMovesMoneyOnce() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("0.00");
        String key = uniqueKey();

        String first = mockMvc.perform(transfer(from, to, "30.00").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(transfer(from, to, "30.00").header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(balanceOf(from)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("30.00");
        assertThat(transfers.findByIdempotencyKey(key)).isPresent();
    }

    @Test
    void repeatedKeyWithDifferentBodyReturns409AndMovesNoMoreMoney() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("0.00");
        String key = uniqueKey();

        mockMvc.perform(transfer(from, to, "30.00").header("Idempotency-Key", key))
                .andExpect(status().isCreated());
        mockMvc.perform(transfer(from, to, "50.00").header("Idempotency-Key", key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_CONFLICT"))
                .andExpect(jsonPath("$.message")
                        .value("Idempotency-Key '" + key + "' was already used for a different transfer"));

        assertThat(balanceOf(from)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("30.00");
    }

    private static MockHttpServletRequestBuilder transfer(Long from, Long to, String amount) {
        return post("/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fromAccountId": %d, "toAccountId": %d, "amount": %s}
                        """.formatted(from, to, amount));
    }

    private Long newAccount(String balance) {
        return accounts.save(new Account("Test", new BigDecimal(balance))).getId();
    }

    private BigDecimal balanceOf(Long id) {
        return accounts.findById(id).orElseThrow().getBalance();
    }

    private static String uniqueKey() {
        return UUID.randomUUID().toString();
    }
}
