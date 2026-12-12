package io.github.brolka.paymentapp.account;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AccountProperties.class)
public class AccountConfig {

    @Bean
    IbanGenerator ibanGenerator(AccountProperties properties) {
        return new IbanGenerator(properties.bankCode());
    }
}
