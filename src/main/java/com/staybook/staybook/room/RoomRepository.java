package com.staybook.staybook.room;

import com.staybook.staybook.booking.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {
    List<Room> findByStatus(RoomStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findByIdForUpdate(@Param("id") Long id);

    @Override
    @EntityGraph(attributePaths = "roomType")
    Optional<Room> findById(Long id);

    boolean existsByRoomNumberIgnoreCase(String roomNumber);
    boolean existsByRoomTypeId(Long roomTypeId);
    long countByRoomTypeId(Long roomTypeId);
    @EntityGraph(attributePaths = "roomType")
    List<Room> findAllByOrderByRoomTypeNameAscRoomNumberAsc();
    @Query("""
        select r from Room r
        where r.roomType.id = :roomTypeId and r.status = com.staybook.staybook.room.RoomStatus.ACTIVE
          and not exists (
            select b.id from Booking b
            where b.room = r and b.status in :heldStatuses
              and b.checkInDate < :checkOut and :checkIn < b.checkOutDate
          )
          and not exists (
            select rb.id from RoomBlock rb
            where rb.room = r and rb.fromDate < :checkOut and rb.toDate >= :checkIn
          )
        order by r.roomNumber
        """)
    List<Room> findAvailableRooms(@Param("roomTypeId") Long roomTypeId,
                                  @Param("checkIn") LocalDate checkIn,
                                  @Param("checkOut") LocalDate checkOut,
                                  @Param("heldStatuses") Collection<BookingStatus> heldStatuses);
}
