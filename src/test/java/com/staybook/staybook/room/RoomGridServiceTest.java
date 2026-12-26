package com.staybook.staybook.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class RoomGridServiceTest {
    private final LocalDate from = LocalDate.of(2026, 12, 1);

    @Test
    void buildsFourteenDaysFromAggregatedBookingsAndBlocks() {
        RoomType type = mock(RoomType.class);
        when(type.getId()).thenReturn(1L);
        when(type.getName()).thenReturn("Deluxe");
        Room room = room(11L, "201", type, RoomStatus.ACTIVE);
        Room secondRoom = room(12L, "202", type, RoomStatus.ACTIVE);
        Room maintenanceRoom = room(13L, "203", type, RoomStatus.MAINTENANCE);

        Booking pending = booking("BK-PENDING", type, room, BookingStatus.PENDING_DEPOSIT, from, from.plusDays(2));
        Booking confirmed = booking("BK-CONFIRMED", type, room, BookingStatus.CONFIRMED,
            from.plusDays(2), from.plusDays(3));
        Booking staying = booking("BK-STAYING", type, room, BookingStatus.CHECKED_IN,
            from.plusDays(3), from.plusDays(4));
        Booking awaiting = booking("BK-AWAITING", type, secondRoom, BookingStatus.AWAITING_CONFIRMATION,
            from.plusDays(6), from.plusDays(7));
        RoomBlock block = mock(RoomBlock.class);
        when(block.getRoom()).thenReturn(room);
        when(block.getFromDate()).thenReturn(from.plusDays(4));
        when(block.getToDate()).thenReturn(from.plusDays(4));

        RoomRepository rooms = mock(RoomRepository.class);
        BookingRepository bookings = mock(BookingRepository.class);
        RoomBlockRepository blocks = mock(RoomBlockRepository.class);
        when(rooms.findAllByOrderByRoomTypeNameAscRoomNumberAsc())
            .thenReturn(List.of(room, secondRoom, maintenanceRoom));
        when(bookings.findOverlappingForRoomGrid(any(), any(), anyCollection()))
            .thenReturn(List.of(pending, confirmed, staying, awaiting));
        when(blocks.findOverlappingForRoomGrid(any(), any())).thenReturn(List.of(block));
        StaticMessageSource messages = new StaticMessageSource();
        for (RoomGridService.Status status : RoomGridService.Status.values())
            messages.addMessage(status.getMessageKey(), Locale.forLanguageTag("vi"), status.name());
        RoomGridService service = new RoomGridService(rooms, bookings, blocks,
            Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")), messages);

        RoomGridService.Grid grid = service.load(from, staff());

        assertEquals(14, grid.dates().size());
        assertEquals(from.plusDays(13), grid.dates().get(13));
        assertEquals(1, grid.groups().size());
        List<RoomGridService.RoomRow> rows = grid.groups().get(0).rooms();
        assertEquals(RoomGridService.Status.HELD, rows.get(0).cells().get(0).status());
        assertEquals("BK-PENDING", rows.get(0).cells().get(1).bookingCode());
        assertEquals(RoomGridService.Status.CONFIRMED, rows.get(0).cells().get(2).status());
        assertEquals(RoomGridService.Status.OCCUPIED, rows.get(0).cells().get(3).status());
        assertEquals(RoomGridService.Status.BLOCKED, rows.get(0).cells().get(4).status());
        assertEquals(RoomGridService.Status.AVAILABLE, rows.get(0).cells().get(5).status());
        assertEquals(RoomGridService.Status.HELD, rows.get(1).cells().get(6).status());
        assertEquals(RoomGridService.Status.BLOCKED, rows.get(2).cells().get(0).status());
        verify(bookings).findOverlappingForRoomGrid(eq(from), eq(from.plusDays(14)), anyCollection());
        verify(blocks).findOverlappingForRoomGrid(eq(from), eq(from.plusDays(13)));
    }

    private Room room(Long id, String number, RoomType type, RoomStatus status) {
        Room room = mock(Room.class);
        when(room.getId()).thenReturn(id);
        when(room.getRoomNumber()).thenReturn(number);
        when(room.getFloor()).thenReturn(2);
        when(room.getRoomType()).thenReturn(type);
        when(room.getStatus()).thenReturn(status);
        return room;
    }

    private Booking booking(String code, RoomType type, Room room, BookingStatus status,
            LocalDate checkIn, LocalDate checkOut) {
        return new Booking(code, "Khách", "0900000000", type, room, checkIn, checkOut,
            100_000, 30_000, status, BookingSource.GUEST_ONLINE, LocalDateTime.of(2026, 11, 1, 10, 0));
    }

    private User staff() {
        return new User("Lễ tân", "staff@example.test", "0900000000", "hash", Role.STAFF,
            UserStatus.ACTIVE, LocalDateTime.of(2026, 1, 1, 0, 0));
    }
}
