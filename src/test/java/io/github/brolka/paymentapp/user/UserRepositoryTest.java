package io.github.brolka.paymentapp.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import io.github.brolka.paymentapp.TestcontainersConfiguration;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    private static final String PASSWORD_HASH = "hash";
    private static final Instant CREATED_AT = Instant.parse("2026-11-22T20:45:00.00Z");

    @Test
    void saveWithDuplicateEmailThrowsException() {
        User user = new User("firstName", "lastName", "firstLastName@example.com", "+48000000001", PASSWORD_HASH, CREATED_AT);
        User otherUser = new User("firstName", "lastName", "firstLastName@example.com", "+48000000002", PASSWORD_HASH, CREATED_AT);

        userRepository.save(user);
        userRepository.flush();

        assertThatThrownBy(() -> userRepository.saveAndFlush(otherUser))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unique_users_email");
    }

    @Test
    void saveWithDuplicatePhoneNumberThrowsException() {
        User user = new User("firstName", "lastName", "firstLastName@example.com", "+48000000001", PASSWORD_HASH, CREATED_AT);
        User otherUser = new User("firstName", "lastName", "otherFirstLastName@example.com", "+48000000001", PASSWORD_HASH, CREATED_AT);

        userRepository.save(user);
        userRepository.flush();

        assertThatThrownBy(() -> userRepository.saveAndFlush(otherUser))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unique_users_phone_number");
    }
}
