package com.staybook.staybook.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingNight;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.i18n.LocaleContextHolder;

class AdminPricingAndBlocksTest {
    private final StaticMessageSource messages = new StaticMessageSource();

    @BeforeEach
    void authenticateAdmin() {
        LocaleContextHolder.setLocale(Locale.ROOT);
        messages.addMessage("admin.season.overlap", Locale.ROOT, "Khoảng ngày bị trùng với mùa giá đã có.");
        messages.addMessage("admin.season.not-found", Locale.ROOT, "Không tìm thấy mùa giá.");
        messages.addMessage("admin.room-type.not-found", Locale.ROOT, "Không tìm thấy loại phòng.");
        messages.addMessage("admin.season.invalid", Locale.ROOT, "Thông tin mùa giá không hợp lệ.");
        messages.addMessage("admin.season.date-order", Locale.ROOT, "Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        messages.addMessage("admin.room-block.booking-conflict", Locale.ROOT,
            "Không thể khóa phòng vì có booking giữ chỗ trong khoảng ngày đã chọn.");
        messages.addMessage("admin.room-block.overlap", Locale.ROOT,
            "Khoảng ngày khóa bị trùng với lịch khóa của phòng.");
        messages.addMessage("admin.room-block.invalid", Locale.ROOT, "Thông tin khóa phòng không hợp lệ.");
        messages.addMessage("admin.room-block.date-order", Locale.ROOT, "Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        messages.addMessage("admin.room.not-found", Locale.ROOT, "Không tìm thấy phòng.");
        messages.addMessage("admin.settings.access-denied", Locale.ROOT, "Yêu cầu đăng nhập tài khoản quản trị.");
        messages.addMessage("admin.settings.user-not-found", Locale.ROOT, "Không tìm thấy tài khoản quản trị.");
        messages.addMessage("admin.audit.season.updated", Locale.ROOT,
            "Cập nhật mùa giá {0}, giá nền từ {1} thành {2}, áp dụng từ {3} đến {4}.");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            "admin@example.test", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void rejectsSeasonDatesThatOverlapIncludingSameEndpoint() {
        SeasonPriceRepository seasons = mock(SeasonPriceRepository.class);
        RoomTypeRepository roomTypes = mock(RoomTypeRepository.class);
        UserRepository users = mock(UserRepository.class);
        AuditService audit = mock(AuditService.class);
        RoomType roomType = roomType(7L);
        when(roomTypes.findByIdForUpdate(7L)).thenReturn(Optional.of(roomType));
        when(seasons.findOverlapping(eq(7L), any(), any(), isNull()))
            .thenReturn(List.of(new SeasonPrice(roomType, "Đợt cũ",
                LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 31), 1_000_000)));
        SeasonPriceAdminService service = new SeasonPriceAdminService(seasons, roomTypes, users, audit, messages);
        SeasonPriceForm form = seasonForm(7L, LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 5));

        BusinessException exception = assertThrows(BusinessException.class, () -> service.save(null, form));

        assertEquals("Khoảng ngày bị trùng với mùa giá đã có.", exception.getMessage());
        verify(seasons, never()).save(any());
    }

    @Test
    void changingSeasonPriceDoesNotChangeExistingBookingTotalsOrNightSnapshots() {
        SeasonPriceRepository seasons = mock(SeasonPriceRepository.class);
        RoomTypeRepository roomTypes = mock(RoomTypeRepository.class);
        UserRepository users = authenticatedUser();
        AuditService audit = mock(AuditService.class);
        RoomType roomType = roomType(7L);
        SeasonPrice existingSeason = new SeasonPrice(roomType, "Mùa lễ",
            LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 31), 100_000);
        when(seasons.findByIdForUpdate(12L)).thenReturn(Optional.of(existingSeason));
        when(roomTypes.findByIdForUpdate(7L)).thenReturn(Optional.of(roomType));
        when(seasons.findOverlapping(eq(7L), any(), any(), eq(12L))).thenReturn(List.of());
        when(seasons.save(any(SeasonPrice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Booking booking = new Booking("BK-261220-0001", "Khách", "0900000000", roomType,
            mock(Room.class), LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22),
            200_000, 60_000, BookingStatus.CONFIRMED, BookingSource.GUEST_ONLINE,
            LocalDateTime.of(2026, 11, 1, 10, 0));
        BookingNight firstNight = new BookingNight(booking, LocalDate.of(2026, 12, 20), 100_000);
        BookingNight secondNight = new BookingNight(booking, LocalDate.of(2026, 12, 21), 100_000);
        SeasonPriceAdminService service = new SeasonPriceAdminService(seasons, roomTypes, users, audit, messages);

        SeasonPriceForm form = seasonForm(7L, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 31));
        form.setBasePrice(250_000);
        service.save(12L, form);

        assertEquals(200_000, booking.getTotalRoomAmount());
        assertEquals(100_000, firstNight.getPrice());
        assertEquals(100_000, secondNight.getPrice());
        assertEquals(250_000, existingSeason.getBasePrice());
        verify(audit).record(any(User.class), eq("SEASON_PRICE_UPDATED"), eq("SEASON_PRICE"), isNull(),
            contains("Cập nhật mùa giá"));
    }

    @Test
    void rejectsRoomBlockWhenItOverlapsHeldBookingAndReturnsAffectedBooking() {
        RoomBlockRepository blocks = mock(RoomBlockRepository.class);
        RoomRepository rooms = mock(RoomRepository.class);
        RoomTypeRepository roomTypes = mock(RoomTypeRepository.class);
        BookingRepository bookings = mock(BookingRepository.class);
        UserRepository users = authenticatedUser();
        Room room = mock(Room.class);
        RoomType type = roomType(7L);
        when(room.getId()).thenReturn(3L);
        when(room.getRoomType()).thenReturn(type);
        when(rooms.findById(3L)).thenReturn(Optional.of(room));
        when(rooms.findByIdForUpdate(3L)).thenReturn(Optional.of(room));
        when(roomTypes.findByIdForUpdate(7L)).thenReturn(Optional.of(type));
        Booking affected = mock(Booking.class);
        when(affected.getCode()).thenReturn("BK-261220-0002");
        when(bookings.findHeldOverlappingRoomBlock(eq(3L), any(), any(), anyCollection()))
            .thenReturn(List.of(affected));
        RoomBlockAdminService service = new RoomBlockAdminService(blocks, rooms, roomTypes, bookings, users, messages);
        RoomBlockForm form = blockForm(3L, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22));

        RoomBlockConflictException exception =
            assertThrows(RoomBlockConflictException.class, () -> service.create(form));

        assertEquals(List.of(affected), exception.getAffectedBookings());
        verify(blocks, never()).save(any());
    }

    @Test
    void rejectsOverlappingRoomBlocksForTheSameRoom() {
        RoomBlockRepository blocks = mock(RoomBlockRepository.class);
        RoomRepository rooms = mock(RoomRepository.class);
        RoomTypeRepository roomTypes = mock(RoomTypeRepository.class);
        BookingRepository bookings = mock(BookingRepository.class);
        UserRepository users = authenticatedUser();
        Room room = mock(Room.class);
        RoomType type = roomType(7L);
        when(room.getId()).thenReturn(3L);
        when(room.getRoomType()).thenReturn(type);
        when(rooms.findById(3L)).thenReturn(Optional.of(room));
        when(rooms.findByIdForUpdate(3L)).thenReturn(Optional.of(room));
        when(roomTypes.findByIdForUpdate(7L)).thenReturn(Optional.of(type));
        when(bookings.findHeldOverlappingRoomBlock(eq(3L), any(), any(), anyCollection())).thenReturn(List.of());
        when(blocks.existsByRoomIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(eq(3L), any(), any()))
            .thenReturn(true);
        RoomBlockAdminService service = new RoomBlockAdminService(blocks, rooms, roomTypes, bookings, users, messages);

        assertThrows(BusinessException.class,
            () -> service.create(blockForm(3L, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22))));
        verify(blocks, never()).save(any());
    }

    private UserRepository authenticatedUser() {
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("admin@example.test")).thenReturn(Optional.of(mock(User.class)));
        return users;
    }

    private RoomType roomType(Long id) {
        RoomType roomType = mock(RoomType.class);
        when(roomType.getId()).thenReturn(id);
        when(roomType.getName()).thenReturn("Deluxe");
        return roomType;
    }

    private SeasonPriceForm seasonForm(Long roomTypeId, LocalDate from, LocalDate to) {
        SeasonPriceForm form = new SeasonPriceForm();
        form.setRoomTypeId(roomTypeId);
        form.setName("Mùa lễ");
        form.setFromDate(from);
        form.setToDate(to);
        form.setBasePrice(150_000);
        return form;
    }

    private RoomBlockForm blockForm(Long roomId, LocalDate from, LocalDate to) {
        RoomBlockForm form = new RoomBlockForm();
        form.setRoomId(roomId);
        form.setFromDate(from);
        form.setToDate(to);
        form.setReason("Bảo trì");
        return form;
    }
}
