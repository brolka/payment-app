package io.github.brolka.paymentapp.auth;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.auth.exception.InvalidCredentialsException;
import io.github.brolka.paymentapp.config.SecurityConfig;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.RegisterRequestDto;
import io.github.brolka.paymentapp.user.RegistrationResult;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserService;
import io.github.brolka.paymentapp.user.exception.EmailAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.PhoneNumberAlreadyTakenException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.shaded.org.checkerframework.checker.units.qual.A;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");
    private static final String ACCOUNT_NUMBER = "00000000000000000000000";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private UserService userService;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void registerWithValidDataReturnsCreatedWithUserData() throws Exception {
        RegisterRequestDto request = validRequest();

        User user = new User(
                "firstName",
                "lastName",
                "firstLastName@example.com",
                "+48123456789",
                "hashed_password",
                NOW);

        Currency currencyMock = mock(Currency.class);
        when(currencyMock.getCode()).thenReturn("PLN");
        when(currencyMock.getDefaultDailyLimit()).thenReturn(BigDecimal.valueOf(20000));

        Account account = new Account(ACCOUNT_NUMBER, NOW, user, currencyMock);

        RegistrationResult registrationResult = new RegistrationResult(user, account);
        when(userService.register(any(RegisterRequestDto.class))).thenReturn(registrationResult);

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.user.firstName").value("firstName"))
                .andExpect(jsonPath("$.user.lastName").value("lastName"))
                .andExpect(jsonPath("$.user.email").value("firstLastName@example.com"))
                .andExpect(jsonPath("$.user.phoneNumber").value("+48123456789"))
                .andExpect(jsonPath("$.user.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.account.accountNumber").value(ACCOUNT_NUMBER))
                .andExpect(jsonPath("$.account.currency").value("PLN"))
                .andExpect(jsonPath("$.account.status").value("ACTIVE"))
                .andExpect(jsonPath("$.length()").value(2));

        verify(userService).register(request);
    }

    @Test
    void registerWithBlankEmailReturnsBadRequestWithFieldError() throws Exception {
        RegisterRequestDto request = new RegisterRequestDto("firstName", "lastName", "", "+48123456789", "secret_password", null);

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/auth/register"))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        verify(userService, never()).register(any());
    }

    @Test
    void registerWithExistingEmailReturnsConflict() throws Exception {
        RegisterRequestDto request = validRequest();

        when(userService.register(request)).thenThrow(new EmailAlreadyTakenException());

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/auth/register"))
                .andExpect(jsonPath("$.detail").value("A user with this email already exists."));
    }

    @Test
    void registerWithExistingPhoneNumberReturnsConflict() throws Exception {
        RegisterRequestDto request = validRequest();

        when(userService.register(request)).thenThrow(new PhoneNumberAlreadyTakenException());

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/auth/register"))
                .andExpect(jsonPath("$.detail").value("A user with this phone number already exists."));
    }

    private RegisterRequestDto validRequest() {
        return new RegisterRequestDto("firstName", "lastName", "firstLastName@example.com", "+48123456789", "secret_password", null);
    }

    @ParameterizedTest(name = "[{index}] invalid {1}")
    @MethodSource("invalidRegisterRequests")
    void registerWithInvalidDataReturnsBadRequestWithFieldError(RegisterRequestDto request, String expectedField) throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[*].field", hasItem(expectedField)));

        verify(userService, never()).register(any());
    }

    private static Stream<Arguments> invalidRegisterRequests() {
        String email = "firstLastName@example.com";
        String phone = "+48123456789";
        String password = "secret_password";

        return Stream.of(
                Arguments.of(new RegisterRequestDto("", "lastName", email, phone, password, null), "firstName"),
                Arguments.of(new RegisterRequestDto("a".repeat(51), "lastName", email, phone, password, null), "firstName"),
                Arguments.of(new RegisterRequestDto("firstName", "", email, phone, password, null), "lastName"),
                Arguments.of(new RegisterRequestDto("firstName", "lastName", "not-an-email", phone, password, null), "email"),
                Arguments.of(new RegisterRequestDto("firstName", "lastName", email, "48123456789", password, null), "phoneNumber"),
                Arguments.of(new RegisterRequestDto("firstName", "lastName", email, phone, "a".repeat(7), null), "password"),
                Arguments.of(new RegisterRequestDto("firstName", "lastName", email, phone, "a".repeat(73), null), "password"),
                Arguments.of(new RegisterRequestDto("firstName", "lastName", email, phone, "a".repeat(73), "pln"), "currency")
        );
    }

    @Test
    void registerWithMalformedJsonReturnsBadRequest() throws Exception {
        // missing closing brace
        String requestBody = """
                {
                "firstName": "firstName",
                "lastName": "lastName",
                "email": "firstLastName@example.com",
                "phoneNumber": "+48123456789",
                "password": "secret_password"
                
                """;

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(userService, never()).register(any());
    }

    @Test
    void registerWithUnsupportedContentTypeReturnsUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verify(userService, never()).register(any());
    }

    @Test
    void registerWithUnexpectedErrorReturnsInternalServerErrorWithoutDetails() throws Exception {
        when(userService.register(any(RegisterRequestDto.class))).thenThrow(new RuntimeException("connection to db-prod-01 failed."));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(not(containsString("connection to db-prod-01 failed."))));
    }

    @Test
    void loginWithValidCredentialsReturnsToken() throws Exception {
        LoginResponseDto response = new LoginResponseDto("test_token", "Bearer", 3600);
        when(authService.login(any(LoginRequestDto.class))).thenReturn(response);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validLoginRequest())))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.accessToken").value("test_token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));

        verify(authService).login(validLoginRequest());
    }

    private LoginRequestDto validLoginRequest() {
        return new LoginRequestDto("firstLastName@example.com", "secret_password");
    }

    @Test
    void loginWithInvalidCredentialsReturnsUnauthorized() throws Exception {
        when(authService.login(any(LoginRequestDto.class))).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validLoginRequest())))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));
    }

    @Test
    void loginWithInvalidRequestReturnsBadRequest() throws Exception {
        LoginRequestDto request = new LoginRequestDto("", "");

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Validation failed."))
                .andExpect(jsonPath("$.instance").value("/auth/login"))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("email"))
                .andExpect(jsonPath("$.errors[1].field").value("password"));

        verifyNoInteractions(authService);
    }
}
