package io.github.brolka.paymentapp.auth;

import io.github.brolka.paymentapp.user.RegisterRequestDto;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserResponseDto;
import io.github.brolka.paymentapp.user.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponseDto register(@Valid @RequestBody RegisterRequestDto request) {
        User user = userService.register(request);

        return UserResponseDto.from(user);
    }
}
