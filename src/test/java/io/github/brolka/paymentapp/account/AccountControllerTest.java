package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.account.exception.*;
import io.github.brolka.paymentapp.config.SecurityConfig;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.currency.exception.UnsupportedCurrencyException;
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
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@Import(SecurityConfig.class)
public class AccountControllerTest {

    private static final String ACCOUNT_NUMBER = "PL07109010140000000000000001";
    private static final String OTHER_ACCOUNT_NUMBER = "PL07109010140000000000000002";
    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private AccountService accountService;

    @Test
    void openAccountWithValidDataReturnsCreatedWithAccountData() throws Exception {
        OpenAccountRequestDto request = validRequest();
        Account account = account("PLN", ACCOUNT_NUMBER);

        when(accountService.openAccount(42L, request.currency())).thenReturn(account);

        mockMvc.perform(post("/accounts")
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$.createdAt").value("2026-12-06T12:00:00Z"))
                .andExpect(jsonPath("$.currency").value("PLN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.dailyLimit").value(20000))
                .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void openAccountWithoutCurrencyReturnsBadRequestWithFieldError() throws Exception {
        OpenAccountRequestDto request = new OpenAccountRequestDto("");

        mockMvc.perform(post("/accounts")
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/accounts"))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("currency"));

        verifyNoInteractions(accountService);
    }

    @Test
    void openAccountWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(accountService);
    }

    @Test
    void openAccountWithExistingAccountInCurrencyReturnsConflict() throws Exception {
        OpenAccountRequestDto request = new OpenAccountRequestDto("PLN");

        when(accountService.openAccount(42L, request.currency())).thenThrow(new AccountAlreadyExistsException("PLN"));

        mockMvc.perform(post("/accounts")
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/accounts"))
                .andExpect(jsonPath("$.detail").value("An account in PLN already exists."));
    }

    @Test
    void openAccountWithUnsupportedCurrencyReturnsUnprocessableContent() throws Exception {
        OpenAccountRequestDto request = new OpenAccountRequestDto("SEK");

        when(accountService.openAccount(42L, request.currency())).thenThrow(new UnsupportedCurrencyException("SEK"));

        mockMvc.perform(post("/accounts")
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.instance").value("/accounts"))
                .andExpect(jsonPath("$.detail").value("Currency SEK is not supported."));
    }

    @Test
    void getAccountsWithTwoAccountsReturnsOkWithAccountList() throws Exception {
        List<Account> accounts = List.of(account("PLN", ACCOUNT_NUMBER), account("EUR", OTHER_ACCOUNT_NUMBER));
        when(accountService.getUserAccounts(42L)).thenReturn(accounts);

        mockMvc.perform(get("/accounts")
                        .with(jwt().jwt(token -> token.subject("42"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].currency").value("PLN"))
                .andExpect(jsonPath("$[1].currency").value("EUR"))
                .andExpect(jsonPath("$[0].accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$[1].accountNumber").value(OTHER_ACCOUNT_NUMBER));
    }

    @Test
    void getAccountsWithNoAccountsReturnsOkWithEmptyList() throws Exception {
        List<Account> accounts = List.of();
        when(accountService.getUserAccounts(42L)).thenReturn(accounts);

        mockMvc.perform(get("/accounts")
                        .with(jwt().jwt(token -> token.subject("42"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void getAccountsWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(accountService);
    }

    @Test
    void closeAccountReturnsOk() throws Exception {
        Account account = account("PLN", ACCOUNT_NUMBER);
        account.close();
        when(accountService.closeAccount(42L, ACCOUNT_NUMBER)).thenReturn(account);

        mockMvc.perform(post("/accounts/{accountNumber}/close", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42"))))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.accountNumber").value(ACCOUNT_NUMBER));
    }

    @Test
    void closeAccountWithNonExistentAccountReturnsNotFound() throws Exception {
        when(accountService.closeAccount(42L, ACCOUNT_NUMBER)).thenThrow(new AccountNotFoundException());

        mockMvc.perform(post("/accounts/{accountNumber}/close", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42"))))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Account not found."));
    }

    @Test
    void closeAccountWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/accounts/{accountNumber}/close", ACCOUNT_NUMBER))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(accountService);
    }

    @Test
    void closeAccountWithNonZeroBalanceReturnsUnprocessableContent() throws Exception {
        when(accountService.closeAccount(42L, ACCOUNT_NUMBER)).thenThrow(new AccountBalanceNotZeroException(ACCOUNT_NUMBER));

        mockMvc.perform(post("/accounts/{accountNumber}/close", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42"))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("Account " + ACCOUNT_NUMBER + " has a non-zero balance and cannot be closed."))
                .andExpect(jsonPath("$.errorCode").value("ACCOUNT_BALANCE_NOT_ZERO"));
    }

    @Test
    void changeDailyLimitReturnsOkWithUpdatedAccount() throws Exception {
        ChangeDailyLimitRequestDto request = new ChangeDailyLimitRequestDto(new BigDecimal("10000"));
        Account account = account("PLN", ACCOUNT_NUMBER);
        account.changeDailyLimit(new BigDecimal("10000"));

        when(accountService.changeDailyLimit(42L, ACCOUNT_NUMBER, new BigDecimal("10000"))).thenReturn(account);

        mockMvc.perform(patch("/accounts/{accountNumber}", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$.createdAt").value("2026-12-06T12:00:00Z"))
                .andExpect(jsonPath("$.currency").value("PLN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.dailyLimit").value(10000))
                .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void changeDailyLimitWithNonExistentAccountReturnsNotFound() throws Exception {
        ChangeDailyLimitRequestDto request = new ChangeDailyLimitRequestDto(new BigDecimal("10000"));

        when(accountService.changeDailyLimit(42L, ACCOUNT_NUMBER, new BigDecimal("10000"))).thenThrow(new AccountNotFoundException());

        mockMvc.perform(patch("/accounts/{accountNumber}", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Account not found."));
    }

    @Test
    void changeDailyLimitWithInvalidDailyLimitReturnsBadRequest() throws Exception {
        ChangeDailyLimitRequestDto request = new ChangeDailyLimitRequestDto(new BigDecimal("-100"));

        mockMvc.perform(patch("/accounts/{accountNumber}", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Validation failed."))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("dailyLimit"));

        verifyNoInteractions(accountService);
    }

    @Test
    void changeDailyLimitAboveMaximumReturnsUnprocessableContent() throws Exception {
        ChangeDailyLimitRequestDto request = new ChangeDailyLimitRequestDto(new BigDecimal("200001"));

        when(accountService.changeDailyLimit(42L, ACCOUNT_NUMBER, new BigDecimal("200001"))).thenThrow(new DailyLimitAboveMaximumException("PLN", new BigDecimal("200000"), new BigDecimal("200001")));

        mockMvc.perform(patch("/accounts/{accountNumber}", ACCOUNT_NUMBER)
                        .with(jwt().jwt(token -> token.subject("42")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("The maximum daily limit for PLN is 200000, but was 200001."))
                .andExpect(jsonPath("$.errorCode").value("DAILY_LIMIT_ABOVE_MAXIMUM"));
    }

    @Test
    void changeDailyLimitWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(patch("/accounts/{accountNumber}", ACCOUNT_NUMBER))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(accountService);
    }

    private OpenAccountRequestDto validRequest() {
        return new OpenAccountRequestDto("PLN");
    }

    private Account account(String currencyCode, String accountNumber) {
        Currency currency = mock(Currency.class);
        when(currency.getCode()).thenReturn(currencyCode);
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        when(currency.getMaxDailyLimit()).thenReturn(new BigDecimal("200000"));

        User user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);

        return new Account(accountNumber, NOW, user, currency);
    }
}
