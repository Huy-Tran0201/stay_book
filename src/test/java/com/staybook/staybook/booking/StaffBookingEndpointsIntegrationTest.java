package com.staybook.staybook.booking;

import com.staybook.staybook.audit.AuditLogRepository;
import com.staybook.staybook.payment.*;
import com.staybook.staybook.pricing.PricingService;
import com.staybook.staybook.room.*;
import com.staybook.staybook.setting.Setting;
import com.staybook.staybook.setting.SettingRepository;
import com.staybook.staybook.user.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaffBookingEndpointsIntegrationTest {

    private static final String STAFF_EMAIL = "staff-endpoint-test@staybook.local";
    private static final String GUEST_EMAIL = "guest-endpoint-test@staybook.local";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private RoomTypeRepository roomTypeRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private BookingNightRepository bookingNightRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private SurchargeRepository surchargeRepository;
    @Autowired private SettingRepository settingRepository;
    @Autowired private PricingService pricingService;
    @Autowired private BookingEventRepository eventRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private java.time.Clock clock;

    private User staff;
    private User guest;
    private RoomType roomType;
    private Room room;

    @BeforeEach
    void setUp() {
        staff = userRepository.findByEmail(STAFF_EMAIL).orElseGet(() ->
                userRepository.save(new User("Staff Test", STAFF_EMAIL, "0901112222",
                        "hash", Role.STAFF, UserStatus.ACTIVE, LocalDateTime.now()))
        );
        guest = userRepository.findByEmail(GUEST_EMAIL).orElseGet(() ->
                userRepository.save(new User("Guest Test", GUEST_EMAIL, "0903334444",
                        "hash", Role.GUEST, UserStatus.ACTIVE, LocalDateTime.now()))
        );
        ensureSetting("deposit.percent", "30");
        ensureSetting("hold.minutes", "30");
        ensureSetting("refund.hours", "48");
        ensureSetting("max.pending.per.guest", "3");

        roomType = roomTypeRepository.save(new RoomType("Deluxe Endpoint Test", 3, 800_000L, RoomTypeStatus.ACTIVE));
        room = roomRepository.save(new Room(nextTestId("EP"), 2, roomType, RoomStatus.ACTIVE));
    }

    private Booking createBooking(BookingStatus status, LocalDate checkIn, LocalDate checkOut) {
        return createBooking(status, checkIn, checkOut, room);
    }

    private Booking createBooking(BookingStatus status, LocalDate checkIn, LocalDate checkOut, Room assignedRoom) {
        String code = nextTestId("BK-EP-");
        Booking booking = new Booking(code, "Khach Test", "0909998888",
                roomType, assignedRoom, checkIn, checkOut, 2_560_000L, 768_000L,
                status, BookingSource.GUEST_ONLINE, LocalDateTime.now());
        booking.setUser(guest);
        return bookingRepository.save(booking);
    }

    private void ensureSetting(String key, String value) {
        settingRepository.findByKey(key).orElseGet(() -> settingRepository.save(new Setting(key, value)));
    }

    private void setSetting(String key, String value) {
        Setting setting = settingRepository.findByKey(key).orElseGet(() -> new Setting(key, value));
        setting.setValue(value);
        settingRepository.save(setting);
    }

    private String nextTestId(String prefix) {
        return prefix + Long.toUnsignedString(System.nanoTime(), 36);
    }

    @Test
    @DisplayName("Tìm phòng hộ hiển thị kết quả và biểu mẫu khách")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffBookingSearchRendersSelectedRoomForm() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        mockMvc.perform(get("/staff/bookings/new")
                        .param("roomTypeId", roomType.getId().toString())
                        .param("checkIn", checkIn.toString())
                        .param("checkOut", checkIn.plusDays(2).toString())
                        .param("guests", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Thu cọc ngay tại quầy")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tiền mặt")));
    }

    @Test
    @DisplayName("Sơ đồ phòng hiển thị trạng thái booking và liên kết chi tiết")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void roomGridRendersBookingCell() throws Exception {
        Booking pending = createBooking(BookingStatus.PENDING_DEPOSIT,
            LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 4));

        mockMvc.perform(get("/staff/room-grid").param("from", "2026-12-01"))
            .andExpect(status().isOk())
            .andExpect(view().name("staff/room-grid"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Giữ chỗ")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString(pending.getCode())));
    }

    @Test
    @DisplayName("Không cho xem hóa đơn trước khi trả phòng")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void invoiceIsRejectedBeforeCheckout() throws Exception {
        Booking booking = createBooking(BookingStatus.CHECKED_IN,
            LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 4));

        mockMvc.perform(get("/staff/bookings/{code}/invoice", booking.getCode()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/staff/bookings/" + booking.getCode()))
            .andExpect(flash().attribute("errorMessage", "Chỉ có thể in hóa đơn sau khi trả phòng."));
    }

    @Test
    @DisplayName("Hóa đơn trả phòng hiển thị tiền từng đêm và thông tin cơ sở")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void checkedOutInvoiceRendersPrintableDetails() throws Exception {
        LocalDate checkIn = LocalDate.of(2026, 12, 2);
        Booking booking = bookingRepository.save(new Booking(nextTestId("BK-INV-"), "Khách Hóa đơn",
            "0909998888", roomType, room, checkIn, checkIn.plusDays(1), 800_000L, 240_000L,
            BookingStatus.CHECKED_OUT, BookingSource.STAFF_ASSISTED, LocalDateTime.now(clock)));
        bookingNightRepository.save(new BookingNight(booking, checkIn, 800_000L));
        paymentRepository.save(new Payment(booking, PaymentType.DEPOSIT, 240_000L,
            PaymentMethod.CASH, "Cọc", staff, LocalDateTime.now(clock)));
        paymentRepository.save(new Payment(booking, PaymentType.EXTRA_PAYMENT, 560_000L,
            PaymentMethod.CASH, "Thanh toán thêm", staff, LocalDateTime.now(clock)));
        setSetting("hotel.name", "Nhà nghỉ kiểm thử");
        setSetting("hotel.address", "Địa chỉ kiểm thử");
        setSetting("hotel.phone", "0901112222");

        mockMvc.perform(get("/staff/bookings/{code}/invoice", booking.getCode()))
            .andExpect(status().isOk())
            .andExpect(view().name("staff/invoice"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Nhà nghỉ kiểm thử")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Khách Hóa đơn")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("800.000 ₫")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("invoice-sheet")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Đối chiếu thanh toán")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Đã thanh toán đủ")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("In hóa đơn")));
    }

    @Test
    @DisplayName("Lễ tân đặt hộ tạo booking không gắn tài khoản và chặn đặt trùng phòng")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffAssistedBookingHasNoGuestAccountAndPreventsOverlap() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        LocalDate checkOut = checkIn.plusDays(2);

        var response = mockMvc.perform(post("/staff/bookings/new").with(csrf())
                        .param("roomTypeId", roomType.getId().toString())
                        .param("checkInDate", checkIn.toString())
                        .param("checkOutDate", checkOut.toString())
                        .param("guestCount", "2")
                        .param("guestName", "Nguyễn Văn Khách")
                        .param("guestPhone", "0905556666"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String code = response.getResponse().getRedirectedUrl()
                .substring(response.getResponse().getRedirectedUrl().lastIndexOf('/') + 1);
        Booking created = bookingRepository.findByCode(code).orElseThrow();
        assertNull(created.getUser());
        assertEquals(BookingSource.STAFF_ASSISTED, created.getSource());
        assertEquals(BookingStatus.PENDING_DEPOSIT, created.getStatus());
        assertEquals("Nguyễn Văn Khách", created.getGuestName());
        assertEquals("0905556666", created.getGuestPhone());

        mockMvc.perform(post("/staff/bookings/new").with(csrf())
                        .param("roomTypeId", roomType.getId().toString())
                        .param("checkInDate", checkIn.toString())
                        .param("checkOutDate", checkOut.toString())
                        .param("guestCount", "1")
                        .param("guestName", "Khách thứ hai")
                        .param("guestPhone", "0907778888"))
                .andExpect(status().isOk())
                .andExpect(view().name("staff/booking-new"))
                .andExpect(model().attributeExists("message"));
        assertEquals(1, bookingRepository.findAll().stream()
                .filter(booking -> booking.getRoomType().getId().equals(roomType.getId())
                    && booking.getCheckInDate().equals(checkIn) && booking.getCheckOutDate().equals(checkOut))
                .count());
    }

    @Test
    @DisplayName("Lễ tân thu cọc ngay thì ghi DEPOSIT và xác nhận booking")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffCanCollectDepositImmediately() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(7);
        LocalDate checkOut = checkIn.plusDays(2);
        long deposit = pricingService.calculate(roomType, checkIn, checkOut).depositAmount();

        var response = mockMvc.perform(post("/staff/bookings/new").with(csrf())
                        .param("roomTypeId", roomType.getId().toString())
                        .param("checkInDate", checkIn.toString())
                        .param("checkOutDate", checkOut.toString())
                        .param("guestCount", "1")
                        .param("guestName", "Khách thu cọc")
                        .param("guestPhone", "0901234567")
                        .param("collectDepositNow", "true")
                        .param("depositReceived", Long.toString(deposit))
                        .param("depositMethod", "CASH"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String code = response.getResponse().getRedirectedUrl()
                .substring(response.getResponse().getRedirectedUrl().lastIndexOf('/') + 1);
        Booking created = bookingRepository.findByCode(code).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, created.getStatus());
        assertNull(created.getUser());
        var depositPayment = paymentRepository.findByBookingIdOrderByRecordedAtAsc(created.getId()).stream()
                .filter(payment -> payment.getType() == PaymentType.DEPOSIT)
                .findFirst().orElseThrow();
        assertEquals(deposit, depositPayment.getAmount());
        assertEquals(PaymentMethod.CASH, depositPayment.getMethod());
    }

    @Test
    @DisplayName("Từ chối thu cọc ngay nếu số tiền thấp hơn mức cọc đã tính")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffCannotCollectInsufficientDeposit() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(7);
        LocalDate checkOut = checkIn.plusDays(2);
        long deposit = pricingService.calculate(roomType, checkIn, checkOut).depositAmount();

        mockMvc.perform(post("/staff/bookings/new").with(csrf())
                        .param("roomTypeId", roomType.getId().toString())
                        .param("checkInDate", checkIn.toString())
                        .param("checkOutDate", checkOut.toString())
                        .param("guestCount", "1")
                        .param("guestName", "Khách thu thiếu cọc")
                        .param("guestPhone", "0901234567")
                        .param("collectDepositNow", "true")
                        .param("depositReceived", Long.toString(deposit - 1))
                        .param("depositMethod", "CASH"))
                .andExpect(status().isOk())
                .andExpect(view().name("staff/booking-new"))
                .andExpect(model().attribute("message", "Số tiền nhận chưa đủ tiền cọc."));
        assertTrue(bookingRepository.findAll().stream()
                .noneMatch(booking -> booking.getGuestName().equals("Khách thu thiếu cọc")));
    }

    @Test
    @DisplayName("Đổi phòng thành công, không đổi giá và giải phóng phòng cũ")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffCanChangeRoomAndOldRoomBecomesAvailable() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        LocalDate checkOut = checkIn.plusDays(3);
        Room newRoom = roomRepository.save(new Room(nextTestId("EP"),
                3, roomType, RoomStatus.ACTIVE));
        Booking booking = createBooking(BookingStatus.CONFIRMED, checkIn, checkOut);
        long originalPrice = booking.getTotalRoomAmount();
        long auditCount = auditLogRepository.count();

        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/change-room").with(csrf())
                        .param("roomId", newRoom.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã đổi phòng thành công."));

        Booking changed = bookingRepository.findByCode(booking.getCode()).orElseThrow();
        assertEquals(newRoom.getId(), changed.getRoom().getId());
        assertEquals(originalPrice, changed.getTotalRoomAmount());
        assertTrue(eventRepository.findByBookingIdOrderByAtAsc(changed.getId()).stream()
                .anyMatch(event -> event.getReason().contains("Đổi phòng")));
        assertEquals(auditCount + 1, auditLogRepository.count());
        assertTrue(roomRepository.findAvailableRooms(roomType.getId(), checkIn, checkOut,
                EnumSet.of(BookingStatus.PENDING_DEPOSIT, BookingStatus.AWAITING_CONFIRMATION,
                    BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN)).stream()
                .anyMatch(available -> available.getId().equals(room.getId())));
        mockMvc.perform(get("/staff/bookings/" + booking.getCode()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đổi phòng")));
    }

    @Test
    @DisplayName("Từ chối đổi sang phòng cùng loại đang có booking chồng lấn")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void staffCannotChangeToOverlappingRoom() throws Exception {
        LocalDate checkIn = LocalDate.now().plusDays(5);
        LocalDate checkOut = checkIn.plusDays(3);
        Room occupiedRoom = roomRepository.save(new Room(nextTestId("EP"),
                3, roomType, RoomStatus.ACTIVE));
        Booking booking = createBooking(BookingStatus.CONFIRMED, checkIn, checkOut);
        createBooking(BookingStatus.CONFIRMED, checkIn, checkOut, occupiedRoom);

        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/change-room").with(csrf())
                        .param("roomId", occupiedRoom.getId().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage",
                    "Phòng được chọn không cùng loại hoặc không còn trống."));

        Booking unchanged = bookingRepository.findByCode(booking.getCode()).orElseThrow();
        assertEquals(room.getId(), unchanged.getRoom().getId());
    }

    @Test
    @DisplayName("Khách (GUEST) không được phép gọi POST /staff/** (403 Forbidden)")
    @WithMockUser(username = GUEST_EMAIL, roles = "GUEST")
    void guestCannotAccessStaffEndpoints() throws Exception {
        Booking booking = createBooking(BookingStatus.CONFIRMED, LocalDate.now(), LocalDate.now().plusDays(2));

        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/check-in").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Thiếu CSRF token bị từ chối 403 Forbidden")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void requestWithoutCsrfIsForbidden() throws Exception {
        Booking booking = createBooking(BookingStatus.CONFIRMED, LocalDate.now(), LocalDate.now().plusDays(2));

        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/check-in"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Lễ tân hoàn thành trọn vòng đời: nhận phòng → phụ phí → thanh toán → trả phòng")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void fullStaffLifecycleCheckInSurchargePaymentCheckOut() throws Exception {
        // 1. Tạo booking CONFIRMED hôm nay, đã có cọc 768.000 ₫
        Booking booking = createBooking(BookingStatus.CONFIRMED, LocalDate.now(), LocalDate.now().plusDays(3));
        paymentRepository.save(new Payment(booking, PaymentType.DEPOSIT, 768_000L, PaymentMethod.BANK_TRANSFER,
                "Cọc", staff, LocalDateTime.now()));

        // 2. Nhận phòng (Check-in) kèm CCCD 4 số cuối
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/check-in")
                        .with(csrf())
                        .param("idDocumentType", "CCCD")
                        .param("idDocumentLast4", "9988"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Nhận phòng thành công."));

        Booking checkedIn = bookingRepository.findByCode(booking.getCode()).orElseThrow();
        assertEquals(BookingStatus.CHECKED_IN, checkedIn.getStatus());
        assertNotNull(checkedIn.getCheckedInAt());
        assertEquals("CCCD - ****9988", checkedIn.getIdDocumentNote());

        // 3. Thêm phụ phí 150.000 ₫
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/surcharges")
                        .with(csrf())
                        .param("name", "Giặt ủi")
                        .param("amount", "150000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã thêm phụ phí thành công."));

        // 4. Thử trả phòng khi chưa thu đủ tiền → báo lỗi "Còn phải thu 1.942.000 ₫."
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/check-out")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", "Còn phải thu 1.942.000 ₫."));

        // 5. Thanh toán thêm 1.942.000 ₫
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/payments")
                        .with(csrf())
                        .param("type", "EXTRA_PAYMENT")
                        .param("amount", "1942000")
                        .param("method", "CASH")
                        .param("note", "Thu tiền mặt khi trả phòng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã ghi nhận thanh toán thành công."));

        // 6. Trả phòng thành công
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/check-out")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Trả phòng thành công."));

        Booking checkedOut = bookingRepository.findByCode(booking.getCode()).orElseThrow();
        assertEquals(BookingStatus.CHECKED_OUT, checkedOut.getStatus());
        assertNotNull(checkedOut.getCheckedOutAt());
    }

    @Test
    @DisplayName("Hủy do cơ sở: hoàn 100% cọc và ghi nhận hoàn tiền Payment(REFUND)")
    @WithMockUser(username = STAFF_EMAIL, roles = "STAFF")
    void facilityCancelAndRefundFlow() throws Exception {
        Booking booking = createBooking(BookingStatus.CONFIRMED, LocalDate.now().plusDays(2), LocalDate.now().plusDays(4));
        paymentRepository.save(new Payment(booking, PaymentType.DEPOSIT, 768_000L, PaymentMethod.BANK_TRANSFER,
                "Cọc", staff, LocalDateTime.now()));

        // Lễ tân hủy do cơ sở
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/cancel")
                        .with(csrf())
                        .param("cause", "FACILITY_CANCEL")
                        .param("reason", "Khách sạn sửa chữa đột xuất"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã hủy đặt phòng thành công."));

        Booking cancelled = bookingRepository.findByCode(booking.getCode()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(768_000L, cancelled.getRefundEligibleAmount());

        // Lễ tân xác nhận đã hoàn tiền
        mockMvc.perform(post("/staff/bookings/" + booking.getCode() + "/refund")
                        .with(csrf())
                        .param("amount", "768000")
                        .param("method", "BANK_TRANSFER")
                        .param("note", "Đã CK hoàn cọc"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã ghi nhận hoàn tiền thành công."));

        // Kiểm tra đã có bản ghi REFUND
        var refundPayments = paymentRepository.findByBookingIdOrderByRecordedAtAsc(cancelled.getId()).stream()
                .filter(p -> p.getType() == PaymentType.REFUND)
                .toList();
        assertEquals(1, refundPayments.size());
        assertEquals(768_000L, refundPayments.get(0).getAmount());
    }
}
