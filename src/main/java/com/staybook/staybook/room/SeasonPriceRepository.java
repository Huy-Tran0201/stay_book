package com.staybook.staybook.room;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SeasonPriceRepository extends JpaRepository<SeasonPrice, Long> {
    boolean existsByRoomTypeId(Long roomTypeId);
    @EntityGraph(attributePaths = "roomType")
    List<SeasonPrice> findAllByOrderByRoomTypeNameAscFromDateAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SeasonPrice s where s.id = :id")
    Optional<SeasonPrice> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select s from SeasonPrice s
        where s.roomType.id = :roomTypeId
          and s.fromDate <= :toDate
          and s.toDate >= :fromDate
          and (:excludedId is null or s.id <> :excludedId)
        """)
    List<SeasonPrice> findOverlapping(@Param("roomTypeId") Long roomTypeId,
                                      @Param("fromDate") LocalDate fromDate,
                                      @Param("toDate") LocalDate toDate,
                                      @Param("excludedId") Long excludedId);
}
