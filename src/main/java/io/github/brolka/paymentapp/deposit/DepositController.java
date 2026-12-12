package io.github.brolka.paymentapp.deposit;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/accounts/{accountNumber}/deposits")
public class DepositController {

    private final DepositService depositService;

    public DepositController(DepositService depositService) {
        this.depositService = depositService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepositResponseDto deposit(@AuthenticationPrincipal Jwt jwt, @PathVariable String accountNumber, @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody DepositRequestDto requestDto) {
        Long userId = Long.valueOf(jwt.getSubject());

        Deposit deposit = depositService.deposit(idempotencyKey, userId, accountNumber, requestDto.amount());

        return DepositResponseDto.from(deposit);
    }
}
