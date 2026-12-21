package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.account.exception.ChangeDailyLimitRequestDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponseDto openAccount(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OpenAccountRequestDto request) {
        Long userId = Long.valueOf(jwt.getSubject());
        Account account = accountService.openAccount(userId, request.currency());

        return AccountResponseDto.from(account);
    }

    @GetMapping
    public List<AccountResponseDto> getAccounts(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        List<Account> accounts = accountService.getUserAccounts(userId);

        return accounts.stream()
                .map(AccountResponseDto::from)
                .toList();
    }

    @PostMapping("/{accountNumber}/close")
    public AccountResponseDto closeAccount(@AuthenticationPrincipal Jwt jwt, @PathVariable String accountNumber) {
        Long userId = Long.valueOf(jwt.getSubject());
        Account account = accountService.closeAccount(userId, accountNumber);

        return AccountResponseDto.from(account);
    }

    @PatchMapping("/{accountNumber}")
    public AccountResponseDto changeDailyLimit(@AuthenticationPrincipal Jwt jwt, @PathVariable String accountNumber, @Valid @RequestBody ChangeDailyLimitRequestDto requestDto) {
        Long userId = Long.valueOf(jwt.getSubject());

        Account account = accountService.changeDailyLimit(userId, accountNumber, requestDto.dailyLimit());

        return AccountResponseDto.from(account);
    }
}
