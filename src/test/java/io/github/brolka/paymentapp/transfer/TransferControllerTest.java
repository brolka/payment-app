package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.config.SecurityConfig;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.transfer.exception.SameSenderAndReceiverException;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TransferController.class)
@Import(SecurityConfig.class)
public class TransferControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T18:45:00Z");
    private static final BigDecimal AMOUNT = new BigDecimal("100");
    private static final String RECEIVER_PHONE = "+48000000002";
    private static final String TITLE = "Rent";
    private static final TransferCommand COMMAND = new TransferCommand(43L, "key", RECEIVER_PHONE, AMOUNT, "PLN", TITLE);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JsonMapper jsonMapper;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoBean
    private TransferService transferService;
    @MockitoBean
    private TransferHistoryService transferHistoryService;

    @Test
    void sendTransferWithNewIdempotencyKeyReturnsCreated() throws Exception {
        Transfer transfer = transfer();
        when(transferService.sendTransfer(COMMAND)).thenReturn(new TransferResult(transfer, true));

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.receiverPhoneNumber").value(RECEIVER_PHONE))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.currency").value("PLN"))
                .andExpect(jsonPath("$.receiverFirstName").value("receiverFirstName"))
                .andExpect(jsonPath("$.receiverLastName").value("receiverLastName"))
                .andExpect(jsonPath("$.title").value(TITLE))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.length()").value(8));
    }

    @Test
    void sendTransferWithSameIdempotencyKeyAndSameRequestReturnsOk() throws Exception {
        Transfer transfer = transfer();
        when(transferService.sendTransfer(COMMAND)).thenReturn(new TransferResult(transfer, false));

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()));
    }

    @Test
    void sendTransferWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/transfers")
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));

        verifyNoInteractions(transferService);
    }

    @Test
    void sendTransferWithoutIdempotencyKeyReturnsBadRequest() throws Exception {
        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Required header 'Idempotency-Key' is not present."));

        verifyNoInteractions(transferService);
    }

    @Test
    void sendTransferWithNonPositiveAmountReturnsBadRequest() throws Exception {
        TransferRequestDto request = new TransferRequestDto(new BigDecimal("-100"), "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Validation failed."))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("amount"));

        verifyNoInteractions(transferService);
    }

    @Test
    void sendTransferToNonExistentReceiverReturnsNotFound() throws Exception {
        when(transferService.sendTransfer(COMMAND)).thenThrow(new UserNotFoundException());

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("User not found."));
    }

    @Test
    void sendTransferWithoutAccountInRequestCurrencyReturnsNotFound() throws Exception {
        when(transferService.sendTransfer(COMMAND)).thenThrow(new AccountNotFoundException());

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Account not found."));
    }

    @Test
    void sendTransferWithSameIdempotencyKeyAndDifferentRequestReturnsConflict() throws Exception {
        when(transferService.sendTransfer(COMMAND)).thenThrow(new IdempotencyKeyConflictException());

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Idempotency-Key was already used for a different request."));
    }

    @Test
    void sendTransferToOwnAccountReturnsUnprocessableContent() throws Exception {
        when(transferService.sendTransfer(COMMAND)).thenThrow(new SameSenderAndReceiverException());

        TransferRequestDto request = new TransferRequestDto(AMOUNT, "PLN", TITLE, RECEIVER_PHONE);

        mockMvc.perform(post("/transfers")
                        .with(jwt().jwt(token -> token.subject("43")))
                        .header("Idempotency-Key", "key")
                        .content(jsonMapper.writeValueAsString(request))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.errorCode").value("SAME_SENDER_AND_RECEIVER"))
                .andExpect(jsonPath("$.detail").value("A transfer cannot be sent to your own account."));
    }

    private Transfer transfer() {
        Currency currency = mock(Currency.class);
        when(currency.getCode()).thenReturn("PLN");
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));

        User sender = new User("senderFirstName", "senderLastName", "sender@example.com", "+48000000001", "senderHash", NOW);
        User receiver = new User("receiverFirstName", "receiverLastName", "receiver@example.com", RECEIVER_PHONE, "receiverHash", NOW);
        Account senderAccount = new Account("PL07109010140000000000000001", NOW, sender, currency);
        Account receiverAccount = new Account("PL07109010140000000000000002", NOW, receiver, currency);

        Transfer transfer = new Transfer(senderAccount, receiverAccount, AMOUNT, TITLE, "key", "requestHash", NOW);
        ReflectionTestUtils.setField(transfer, "id", 1L);

        return transfer;
    }

    @Test
    void getTransferHistoryReturnsOkWithPageOfTransfers() throws Exception {
        List<TransferHistoryItemDto> transfers = List.of(new TransferHistoryItemDto(
                1L,
                TransferDirection.SENT,
                "firstName",
                "lastName",
                "+48000000001",
                new BigDecimal("100"),
                "PLN",
                "Rent",
                Instant.parse("2026-12-15T18:45:00Z")));

        Pageable pageable = PageRequest.of(0, 4);
        when(transferHistoryService.getTransferHistory(1L, 0, 4)).thenReturn(new PageImpl<>(transfers, pageable, 1));

        mockMvc.perform(get("/transfers")
                .with(jwt().jwt(token -> token.subject("1")))
                .param("page", "0")
                .param("size", "4")
        ).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].direction").value("SENT"))
                .andExpect(jsonPath("$.content[0].counterpartyFirstName").value("firstName"))
                .andExpect(jsonPath("$.content[0].amount").value(100))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(4))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void getTransferHistoryWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/transfers")
                        .param("page", "0")
                        .param("size", "4")
                ).andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Authentication is required to access this resource."));
    }

    @Test
    void getTransferHistoryWithNegativePageReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/transfers")
                        .with(jwt().jwt(token -> token.subject("1")))
                        .param("page", "-1")
                        .param("size", "4")
                ).andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Validation failure"));
    }

    @Test
    void getTransferHistoryWithTooLargeReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/transfers")
                        .with(jwt().jwt(token -> token.subject("1")))
                        .param("page", "1")
                        .param("size", "101")
                ).andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/transfers"))
                .andExpect(jsonPath("$.detail").value("Validation failure"));
    }

    @Test
    void getTransferHistoryWithoutParametersReturnsOkWithDefaultValues() throws Exception {
        List<TransferHistoryItemDto> transfers = List.of(new TransferHistoryItemDto(
                1L,
                TransferDirection.SENT,
                "firstName",
                "lastName",
                "+48000000001",
                new BigDecimal("100"),
                "PLN",
                "Rent",
                Instant.parse("2026-12-15T18:45:00Z")));

        Pageable pageable = PageRequest.of(0, 20);
        when(transferHistoryService.getTransferHistory(1L, 0, 20)).thenReturn(new PageImpl<>(transfers, pageable, 1));

        mockMvc.perform(get("/transfers")
                        .with(jwt().jwt(token -> token.subject("1")))
                ).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }
}
