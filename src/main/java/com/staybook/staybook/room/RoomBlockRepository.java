package com.staybook.staybook.room;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.time.LocalDate;
import java.util.List;

public interface RoomBlockRepository extends JpaRepository<RoomBlock, Long> {
    boolean existsByRoomIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(
        Long roomId, LocalDate toDate, LocalDate fromDate);

    @EntityGraph(attributePaths = {"room", "room.roomType"})
    List<RoomBlock> findAllByOrderByFromDateAscToDateAsc();

    @EntityGraph(attributePaths = "room")
    @org.springframework.data.jpa.repository.Query(
        "select b from RoomBlock b where b.fromDate <= :toDate and b.toDate >= :fromDate")
    List<RoomBlock> findOverlappingForRoomGrid(
        @org.springframework.data.repository.query.Param("fromDate") LocalDate fromDate,
        @org.springframework.data.repository.query.Param("toDate") LocalDate toDate);
}
