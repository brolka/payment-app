package io.github.brolka.paymentapp.user;

import io.github.brolka.paymentapp.user.exception.EmailAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.PhoneNumberAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public User register(RegisterRequestDto request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyTakenException();
        }

        if (userRepository.existsByPhoneNumber(request.phoneNumber())) {
            throw new PhoneNumberAlreadyTakenException();
        }

        String hashedPassword = passwordEncoder.encode(request.password());

        User user = new User(
                request.firstName(),
                request.lastName(),
                request.email(),
                request.phoneNumber(),
                hashedPassword,
                Instant.now(clock));

        try {
            return userRepository.saveAndFlush(user);

        } catch (DataIntegrityViolationException exc) {
            if (exc.getCause() instanceof ConstraintViolationException cve) {
                String constraintName = cve.getConstraintName();

                if ("unique_users_email".equals(constraintName)) {
                    throw new EmailAlreadyTakenException();
                }

                if ("unique_users_phone_number".equals(constraintName)) {
                    throw new PhoneNumberAlreadyTakenException();
                }
            }
            throw exc;
        }
    }

    @Transactional(readOnly = true)
    public User getUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException());
    }
}
