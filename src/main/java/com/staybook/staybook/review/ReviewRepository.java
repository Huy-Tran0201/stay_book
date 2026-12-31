package com.staybook.staybook.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    boolean existsByBookingId(Long bookingId);
    boolean existsByRoomTypeId(Long roomTypeId);
    Optional<Review> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = {"user", "roomType"})
    List<Review> findByRoomTypeIdAndHiddenFalseOrderByCreatedAtDesc(Long roomTypeId);

    @Query("select avg(r.stars) from Review r where r.roomType.id = :roomTypeId and r.hidden = false")
    Double averageVisibleStars(@Param("roomTypeId") Long roomTypeId);

    @EntityGraph(attributePaths = {"booking", "user", "roomType"})
    List<Review> findAllByOrderByCreatedAtDesc();
}
