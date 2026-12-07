package com.kxxin.mini_wallet_api.controller;

import com.jayway.jsonpath.JsonPath;
import com.kxxin.mini_wallet_api.entity.Account;
import com.kxxin.mini_wallet_api.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountTransfersControllerTests {

    private final MockMvc mockMvc;
    private final AccountRepository accounts;

    @Autowired
    AccountTransfersControllerTests(MockMvc mockMvc, AccountRepository accounts) {
        this.mockMvc = mockMvc;
        this.accounts = accounts;
    }

    @Test
    void returnsSentAndReceivedTransfersNewestFirst() throws Exception {
        Long a = newAccount("100.00");
        Long b = newAccount("100.00");
        Long c = newAccount("100.00");

        Number first = transfer(a, b, "10.00");    // a sends
        Number second = transfer(c, a, "20.00");   // a receives
        transfer(b, c, "5.00");                    // a not involved
        Number third = transfer(a, c, "30.00");    // a sends

        mockMvc.perform(get("/accounts/" + a + "/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(third))
                .andExpect(jsonPath("$[0].fromAccountId").value(a))
                .andExpect(jsonPath("$[0].toAccountId").value(c))
                .andExpect(jsonPath("$[0].amount").value(30.00))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[1].id").value(second))
                .andExpect(jsonPath("$[1].fromAccountId").value(c))
                .andExpect(jsonPath("$[1].toAccountId").value(a))
                .andExpect(jsonPath("$[2].id").value(first));
    }

    @Test
    void accountWithoutTransfersReturnsEmptyList() throws Exception {
        Long a = newAccount("0.00");

        mockMvc.perform(get("/accounts/" + a + "/transfers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        mockMvc.perform(get("/accounts/999999/transfers"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Account 999999 not found"));
    }

    @Test
    void nonNumericIdReturns400() throws Exception {
        mockMvc.perform(get("/accounts/abc/transfers"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
    }

    private Number transfer(Long from, Long to, String amount) throws Exception {
        String body = mockMvc.perform(post("/transfers")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fromAccountId": %d, "toAccountId": %d, "amount": %s}
                                """.formatted(from, to, amount)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private Long newAccount(String balance) {
        return accounts.save(new Account("Test", new BigDecimal(balance))).getId();
    }
}
