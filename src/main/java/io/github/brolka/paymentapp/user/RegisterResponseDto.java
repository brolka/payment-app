package io.github.brolka.paymentapp.user;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountResponseDto;

public record RegisterResponseDto(
        UserResponseDto user,
        AccountResponseDto account
) {

    public static RegisterResponseDto from(User user, Account account) {
        UserResponseDto userResponseDto = UserResponseDto.from(user);
        AccountResponseDto accountResponseDto = AccountResponseDto.from(account);

        return new RegisterResponseDto(userResponseDto, accountResponseDto);
    }
}
