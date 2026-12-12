package io.github.brolka.paymentapp.account;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AccountRepository extends JpaRepository<Account, Long> {

    @Query(value = "SELECT nextval('account_number_seq')", nativeQuery = true)
    long nextAccountNumberSequence();

    boolean existsByUserIdAndCurrencyCode(Long userId, String currencyCode);

    List<Account> findAllByUserIdOrderByCreatedAtAscIdAsc(Long userId);
}
