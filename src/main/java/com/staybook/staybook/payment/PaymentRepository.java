package com.staybook.staybook.payment;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

public interface PaymentRepository extends Repository<Payment, Long> {
    Payment save(Payment payment);
    java.util.List<Payment> findByBookingIdOrderByRecordedAtAsc(Long bookingId);

    @Query("""
        select new com.staybook.staybook.payment.PaymentReportEntry(p.recordedAt, p.type, p.amount)
        from Payment p
        where p.recordedAt >= :from and p.recordedAt < :to
        """)
    List<PaymentReportEntry> findReportEntries(@Param("from") LocalDateTime from,
                                               @Param("to") LocalDateTime to);
}
