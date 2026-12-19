package io.github.brolka.paymentapp.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    @Query(value = "SELECT nextval('account_number_seq')", nativeQuery = true)
    long nextAccountNumberSequence();

    boolean existsByUserIdAndCurrencyCode(Long userId, String currencyCode);

    List<Account> findAllByUserIdOrderByCreatedAtAscIdAsc(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateByAccountNumberAndUserId(String accountNumber, Long userId);

    @Query("select a.id from Account a where a.user.id = :userId and a.currency.code = :currencyCode")
    Optional<Long> findIdByUserIdAndCurrencyCode(@Param("userId") Long userId, @Param("currencyCode") String currencyCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Account> findForUpdateById(Long id);
}