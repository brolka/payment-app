package io.github.brolka.paymentapp.deposit;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<DepositResponseDto> deposit(@AuthenticationPrincipal Jwt jwt, @PathVariable String accountNumber, @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody DepositRequestDto requestDto) {
        Long userId = Long.valueOf(jwt.getSubject());

        DepositResult depositResult = depositService.deposit(idempotencyKey, userId, accountNumber, requestDto.amount());
        DepositResponseDto depositResponse = DepositResponseDto.from(depositResult.deposit());
        HttpStatus status = depositResult.newDeposit() ? HttpStatus.CREATED : HttpStatus.OK;

        return ResponseEntity.status(status).body(depositResponse);
    }
}
