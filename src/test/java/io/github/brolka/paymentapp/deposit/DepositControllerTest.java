package io.github.brolka.paymentapp.deposit;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.exception.AccountClosedException;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.config.SecurityConfig;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DepositController.class)
@Import(SecurityConfig.class)
public class DepositControllerTest {

    private static final String ACCOUNT_NUMBER = "PL07109010140000000000000001";
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    private static final BigDecimal AMOUNT = new BigDecimal("100");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private DepositService depositService;

    @Test
    void depositWithNewIdempotencyKeyReturnsCreated() throws Exception {
        Deposit deposit = new Deposit(account("PLN", ACCOUNT_NUMBER), AMOUNT, "key", "requestHash", NOW);
        DepositResult depositResult = new DepositResult(deposit, true);
        when(depositService.deposit("key", 43L, ACCOUNT_NUMBER, AMOUNT)).thenReturn(depositResult);

        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.currency").value("PLN"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void depositWithSameIdempotencyKeyAndSameRequestReturnsOk() throws Exception {
        Deposit deposit = new Deposit(account("PLN", ACCOUNT_NUMBER), AMOUNT, "key", "requestHash", NOW);
        DepositResult depositResult = new DepositResult(deposit, false);
        when(depositService.deposit("key", 43L, ACCOUNT_NUMBER, AMOUNT)).thenReturn(depositResult);

        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.currency").value("PLN"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void depositWithSameIdempotencyKeyAndDifferentRequestReturnsConflict() throws Exception {
        when(depositService.deposit("key", 43L, ACCOUNT_NUMBER, AMOUNT)).thenThrow(new IdempotencyKeyConflictException());

        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/accounts/" + ACCOUNT_NUMBER + "/deposits"))
                .andExpect(jsonPath("$.detail").value("Idempotency-Key was already used for a different request."));
    }

    @Test
    void depositToNonExistentAccountReturnsNotFound() throws Exception {
        when(depositService.deposit("key", 43L, ACCOUNT_NUMBER, AMOUNT)).thenThrow(new AccountNotFoundException());

        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/accounts/" + ACCOUNT_NUMBER + "/deposits"))
                .andExpect(jsonPath("$.detail").value("Account not found."));
    }

    @Test
    void depositWithNonPositiveAmountReturnsBadRequest() throws Exception {
        DepositRequestDto request = new DepositRequestDto(new BigDecimal("-100"));

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/accounts/" + ACCOUNT_NUMBER + "/deposits"))
                .andExpect(jsonPath("$.detail").value("Validation failed."))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("amount"));

        verifyNoInteractions(depositService);
    }

    @Test
    void depositWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.instance").value("/accounts/" + ACCOUNT_NUMBER + "/deposits"))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(depositService);
    }

    @Test
    void depositWithoutIdempotencyKeyReturnsBadRequest() throws Exception {
        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Required header 'Idempotency-Key' is not present."));

        verifyNoInteractions(depositService);
    }

    @Test
    void depositToClosedAccountReturnsUnprocessableContent() throws Exception {
        when(depositService.deposit("key", 43L, ACCOUNT_NUMBER, AMOUNT)).thenThrow(new AccountClosedException(ACCOUNT_NUMBER));

        DepositRequestDto request = new DepositRequestDto(AMOUNT);

        mockMvc.perform(post("/accounts/{accountNumber}/deposits", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.instance").value("/accounts/" + ACCOUNT_NUMBER + "/deposits"))
                .andExpect(jsonPath("$.detail").value("Account " + ACCOUNT_NUMBER + " is closed."))
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_CLOSED"));
    }

    private Account account(String currencyCode, String accountNumber) {
        Currency currency = mock(Currency.class);
        when(currency.getCode()).thenReturn(currencyCode);
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));

        User user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);

        return new Account(accountNumber, NOW, user, currency);
    }
}
