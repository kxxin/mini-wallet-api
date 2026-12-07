package com.kxxin.mini_wallet_api.controller;

import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.repository.AccountRepository;
import com.kxxin.mini_wallet_api.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two requests with the same Idempotency-Key racing each other. */
@SpringBootTest
@AutoConfigureMockMvc
class TransferIdempotencyRaceTests {

    private final MockMvc mockMvc;
    private final AccountRepository accounts;

    @MockitoSpyBean
    private TransferRepository transfers;

    @Autowired
    TransferIdempotencyRaceTests(MockMvc mockMvc, AccountRepository accounts) {
        this.mockMvc = mockMvc;
        this.accounts = accounts;
    }

    @Test
    void uniqueKeyViolationReturnsTheWinningTransferInsteadOf500() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("0.00");
        String key = UUID.randomUUID().toString();

        String first = mockMvc.perform(transfer(from, to, "30.00", key))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        // Make the losing request miss the winner on both service checks, as if both
        // ran before it committed, so it really inserts and hits the unique constraint.
        // The third lookup (the controller's fallback) goes to the database.
        // (Repositories are interfaces, so "the real method" is the spy's default answer,
        // which delegates to the real repository.)
        Answer<?> realRepository = mockingDetails(transfers).getMockCreationSettings().getDefaultAnswer();
        doReturn(Optional.empty()).doReturn(Optional.empty()).doAnswer(realRepository)
                .when(transfers).findByIdempotencyKey(key);

        String second = mockMvc.perform(transfer(from, to, "30.00", key))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(balanceOf(from)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("30.00");
    }

    @Test
    void uniqueKeyViolationWithDifferentBodyReturns409() throws Exception {
        Long from = newAccount("100.00");
        Long to = newAccount("0.00");
        String key = UUID.randomUUID().toString();

        mockMvc.perform(transfer(from, to, "30.00", key)).andExpect(status().isCreated());

        Answer<?> realRepository = mockingDetails(transfers).getMockCreationSettings().getDefaultAnswer();
        doReturn(Optional.empty()).doReturn(Optional.empty()).doAnswer(realRepository)
                .when(transfers).findByIdempotencyKey(key);

        mockMvc.perform(transfer(from, to, "45.00", key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_CONFLICT"));

        assertThat(balanceOf(from)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("30.00");
    }

    @Test
    void simultaneousRequestsWithSameKeyAllGetTheSameTransferAndMoveMoneyOnce() throws Exception {
        // The amount is the whole balance, so before the fix the losers got 400 INSUFFICIENT_FUNDS.
        Long from = newAccount("50.00");
        Long to = newAccount("0.00");
        String key = UUID.randomUUID().toString();
        int threads = 8;

        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mockMvc.perform(transfer(from, to, "50.00", key)).andReturn();
                }));
            }
            start.countDown();

            String expected = null;
            for (Future<MvcResult> result : results) {
                var response = result.get().getResponse();
                assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
                if (expected == null) {
                    expected = response.getContentAsString();
                }
                assertThat(response.getContentAsString()).isEqualTo(expected);
            }
        }

        assertThat(balanceOf(from)).isEqualByComparingTo("0.00");
        assertThat(balanceOf(to)).isEqualByComparingTo("50.00");
    }

    private static MockHttpServletRequestBuilder transfer(Long from, Long to, String amount, String key) {
        return post("/transfers")
                .header("Idempotency-Key", key)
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
}
