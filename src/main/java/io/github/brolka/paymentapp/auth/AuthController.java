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
    private final AuthService authService;

    public AuthController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponseDto register(@Valid @RequestBody RegisterRequestDto request) {
        User user = userService.register(request);

        return UserResponseDto.from(user);
    }

    @PostMapping("/login")
    public LoginResponseDto login(@Valid @RequestBody LoginRequestDto request) {
        return authService.login(request);
    }
}
