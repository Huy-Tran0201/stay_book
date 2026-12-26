package com.staybook.staybook.room;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomGridService {
    private static final int DAY_COUNT = 14;
    private static final EnumSet<BookingStatus> GRID_STATUSES = EnumSet.of(
        BookingStatus.PENDING_DEPOSIT, BookingStatus.AWAITING_CONFIRMATION, BookingStatus.CONFIRMED,
        BookingStatus.CHECKED_IN, BookingStatus.CHECKED_OUT);

    private final RoomRepository rooms;
    private final BookingRepository bookings;
    private final RoomBlockRepository blocks;
    private final Clock clock;
    private final MessageSource messages;

    public RoomGridService(RoomRepository rooms, BookingRepository bookings, RoomBlockRepository blocks,
            Clock clock, MessageSource messages) {
        this.rooms = rooms;
        this.bookings = bookings;
        this.blocks = blocks;
        this.clock = clock;
        this.messages = messages;
    }

    @Transactional(readOnly = true)
    public Grid load(LocalDate from, User actor) {
        requireStaff(actor);
        if (from == null) throw new BusinessException("Ngày bắt đầu không hợp lệ.");

        LocalDate to = from.plusDays(DAY_COUNT);
        List<LocalDate> dates = IntStream.range(0, DAY_COUNT).mapToObj(from::plusDays).toList();
        List<Room> allRooms = rooms.findAllByOrderByRoomTypeNameAscRoomNumberAsc();
        Map<Long, List<Booking>> bookingsByRoom = new LinkedHashMap<>();
        bookings.findOverlappingForRoomGrid(from, to, GRID_STATUSES)
            .forEach(booking -> bookingsByRoom.computeIfAbsent(booking.getRoom().getId(), ignored -> new ArrayList<>())
                .add(booking));
        Map<Long, List<RoomBlock>> blocksByRoom = new LinkedHashMap<>();
        blocks.findOverlappingForRoomGrid(from, to.minusDays(1))
            .forEach(block -> blocksByRoom.computeIfAbsent(block.getRoom().getId(), ignored -> new ArrayList<>())
                .add(block));

        Map<Long, List<Room>> roomsByType = new LinkedHashMap<>();
        allRooms.forEach(room -> roomsByType.computeIfAbsent(room.getRoomType().getId(), ignored -> new ArrayList<>())
            .add(room));
        List<RoomGroup> groups = roomsByType.values().stream()
            .map(typeRooms -> new RoomGroup(typeRooms.get(0).getRoomType().getName(),
                typeRooms.stream().map(room -> toRow(room, dates,
                    bookingsByRoom.getOrDefault(room.getId(), List.of()),
                    blocksByRoom.getOrDefault(room.getId(), List.of()))).toList()))
            .toList();

        return new Grid(from, dates, groups, from.minusDays(DAY_COUNT), from.plusDays(DAY_COUNT),
            LocalDate.now(clock));
    }

    private RoomRow toRow(Room room, List<LocalDate> dates, List<Booking> roomBookings,
            List<RoomBlock> roomBlocks) {
        List<Cell> cells = dates.stream().map(date -> {
            if (room.getStatus() != RoomStatus.ACTIVE
                    || roomBlocks.stream().anyMatch(block -> !date.isBefore(block.getFromDate())
                        && !date.isAfter(block.getToDate()))) {
                return new Cell(date, Status.BLOCKED, label(Status.BLOCKED), null);
            }
            Booking booking = roomBookings.stream()
                .filter(item -> !date.isBefore(item.getCheckInDate()) && date.isBefore(item.getCheckOutDate()))
                .findFirst().orElse(null);
            return booking == null
                ? new Cell(date, Status.AVAILABLE, label(Status.AVAILABLE), null)
                : new Cell(date, statusFor(booking.getStatus()),
                    label(statusFor(booking.getStatus())), booking.getCode());
        }).toList();
        return new RoomRow(room.getRoomNumber(), room.getFloor(), cells);
    }

    private String label(Status status) {
        return messages.getMessage(status.getMessageKey(), null, java.util.Locale.forLanguageTag("vi"));
    }

    private Status statusFor(BookingStatus status) {
        return switch (status) {
            case PENDING_DEPOSIT, AWAITING_CONFIRMATION -> Status.HELD;
            case CONFIRMED -> Status.CONFIRMED;
            case CHECKED_IN, CHECKED_OUT -> Status.OCCUPIED;
            default -> Status.AVAILABLE;
        };
    }

    private void requireStaff(User actor) {
        if (actor == null || (actor.getRole() != Role.STAFF && actor.getRole() != Role.ADMIN))
            throw new BusinessException("Chỉ lễ tân hoặc quản trị mới được xem sơ đồ phòng.");
    }

    public enum Status {
        AVAILABLE("available", "staff.room-grid.status.available"),
        HELD("held", "staff.room-grid.status.held"),
        CONFIRMED("confirmed", "staff.room-grid.status.confirmed"),
        OCCUPIED("occupied", "staff.room-grid.status.occupied"),
        BLOCKED("blocked", "staff.room-grid.status.blocked");

        private final String cssClass;
        private final String messageKey;

        Status(String cssClass, String messageKey) {
            this.cssClass = cssClass;
            this.messageKey = messageKey;
        }

        public String getCssClass() { return cssClass; }
        public String getMessageKey() { return messageKey; }
    }

    public record Cell(LocalDate date, Status status, String label, String bookingCode) {}
    public record RoomRow(String roomNumber, int floor, List<Cell> cells) {}
    public record RoomGroup(String roomTypeName, List<RoomRow> rooms) {}
    public record Grid(LocalDate from, List<LocalDate> dates, List<RoomGroup> groups,
                       LocalDate previousFrom, LocalDate nextFrom, LocalDate today) {}
}
