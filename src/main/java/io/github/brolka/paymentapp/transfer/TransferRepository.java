package io.github.brolka.paymentapp.transfer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    Optional<Transfer> findBySenderAccountIdAndIdempotencyKey(Long senderAccountId, String idempotencyKey);

    @Query("select coalesce(sum(t.amount), 0) from Transfer t where t.senderAccount.id = :senderAccountId and t.createdAt >= :from and t.createdAt < :to")
    BigDecimal sumAmountBySenderAccountIdAndCreatedAtBetween(@Param("senderAccountId") Long senderAccountId, @Param("from") Instant from, @Param("to") Instant to);
}
