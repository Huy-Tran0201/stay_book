package com.staybook.staybook.config;

import com.staybook.staybook.booking.*;
import com.staybook.staybook.payment.PaymentRepository;
import com.staybook.staybook.payment.SurchargeRepository;
import com.staybook.staybook.payment.PaymentService;
import com.staybook.staybook.payment.PaymentMethod;
import com.staybook.staybook.payment.InvoiceService;
import com.staybook.staybook.room.RoomTypeRepository;
import com.staybook.staybook.room.AvailabilityResult;
import com.staybook.staybook.room.AvailabilityService;
import com.staybook.staybook.room.RoomGridService;
import com.staybook.staybook.pricing.PricingService;
import com.staybook.staybook.setting.SettingRepository;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.staybook.staybook.common.exception.BusinessException;

@Controller
public class StaffController {
    private final BookingRepository bookings;
    private final BookingNightRepository nights;
    private final BookingEventRepository events;
    private final RoomTypeRepository roomTypes;
    private final PaymentRepository payments;
    private final SurchargeRepository surcharges;
    private final PaymentService paymentService;
    private final BookingService bookingService;
    private final UserRepository users;
    private final Clock clock;
    private final AvailabilityService availabilityService;
    private final PricingService pricingService;
    private final SettingRepository settings;
    private final MessageSource messageSource;
    private final RoomGridService roomGridService;
    private final InvoiceService invoiceService;

    public StaffController(BookingRepository bookings, BookingNightRepository nights,
            BookingEventRepository events, RoomTypeRepository roomTypes,
            PaymentRepository payments, SurchargeRepository surcharges,
            PaymentService paymentService, BookingService bookingService,
            UserRepository users, Clock clock, AvailabilityService availabilityService,
            PricingService pricingService, SettingRepository settings, MessageSource messageSource,
            RoomGridService roomGridService, InvoiceService invoiceService) {
        this.bookings = bookings;
        this.nights = nights;
        this.events = events;
        this.roomTypes = roomTypes;
        this.payments = payments;
        this.surcharges = surcharges;
        this.paymentService = paymentService;
        this.bookingService = bookingService;
        this.users = users;
        this.clock = clock;
        this.availabilityService = availabilityService;
        this.pricingService = pricingService;
        this.settings = settings;
        this.messageSource = messageSource;
        this.roomGridService = roomGridService;
        this.invoiceService = invoiceService;
    }

    @GetMapping("/staff/room-grid")
    public String roomGrid(@RequestParam(required = false) LocalDate from,
            Authentication auth, Model model) {
        LocalDate start = from == null ? LocalDate.now(clock) : from;
        model.addAttribute("grid", roomGridService.load(start, currentUser(auth)));
        return "staff/room-grid";
    }

    @GetMapping("/staff/bookings/{code}/invoice")
    public String invoice(@PathVariable String code, Authentication auth, Model model,
            RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("invoice", invoiceService.load(code, currentUser(auth)));
            return "staff/invoice";
        } catch (BusinessException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
            return "redirect:/staff/bookings/" + code;
        }
    }

    @GetMapping("/staff/today")
    public String today(Model model) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        List<Booking> confirmed = bookings.findByStatus(BookingStatus.CONFIRMED);
        List<Booking> checkedIn = bookings.findByStatus(BookingStatus.CHECKED_IN);
        List<Booking> awaiting = bookings.findByStatus(BookingStatus.AWAITING_CONFIRMATION);
        List<Booking> pending = bookings.findByStatus(BookingStatus.PENDING_DEPOSIT);

        model.addAttribute("checkIns", confirmed.stream()
            .filter(b -> b.getCheckInDate().equals(today)).toList());
        model.addAttribute("checkOuts", checkedIn.stream()
            .filter(b -> b.getCheckOutDate().equals(today)).toList());
        model.addAttribute("staying", checkedIn);
        model.addAttribute("awaiting", awaiting);
        model.addAttribute("pending", pending.stream()
            .filter(b -> b.getHoldExpiresAt() != null && b.getHoldExpiresAt().isAfter(now)).toList());

        List<Booking> overdueAwaiting = awaiting.stream()
            .filter(b -> events.findByBookingIdOrderByAtAsc(b.getId()).stream()
                .filter(e -> e.getToStatus() == BookingStatus.AWAITING_CONFIRMATION)
                .map(com.staybook.staybook.booking.BookingEvent::getAt)
                .findFirst()
                .map(reportedAt -> reportedAt.isBefore(now.minusHours(24)))
                .orElse(false)).toList();
        model.addAttribute("overdueCodes", overdueAwaiting.stream().map(Booking::getCode).toList());
        model.addAttribute("today", today);
        return "staff/today";
    }

    @GetMapping("/staff/bookings")
    public String bookings(@RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) LocalDate checkIn,
            @RequestParam(required = false) LocalDate checkOut,
            @RequestParam(required = false) Long roomTypeId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        String searchText = search == null || search.isBlank() ? null : search.trim();
        model.addAttribute("result", bookings.search(status, checkIn, checkOut, roomTypeId, searchText, pageable));
        model.addAttribute("roomTypes", roomTypes.findAll());
        model.addAttribute("statuses", BookingStatus.values());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("checkIn", checkIn);
        model.addAttribute("checkOut", checkOut);
        model.addAttribute("roomTypeId", roomTypeId);
        model.addAttribute("search", searchText);
        return "staff/bookings";
    }

    @GetMapping("/staff/bookings/{code}")
    public String bookingDetail(@PathVariable String code, Authentication auth, Model model) {
        Booking booking = bookings.findByCode(code)
            .orElseThrow(() -> new com.staybook.staybook.common.exception.ResourceNotFoundException("Không tìm thấy đặt phòng."));
        populateDetail(model, booking);
        model.addAttribute("availableRoomsForChange", bookingService.availableRoomsForChange(code, currentUser(auth)));
        return "staff/booking-detail";
    }

    @GetMapping("/staff/bookings/new")
    public String newBooking(@RequestParam(required = false) Long roomTypeId,
            @RequestParam(required = false) LocalDate checkIn,
            @RequestParam(required = false) LocalDate checkOut,
            @RequestParam(required = false) Integer guests, Model model) {
        LocalDate arrival = checkIn == null ? LocalDate.now(clock) : checkIn;
        BookingForm form = new BookingForm();
        form.setRoomTypeId(roomTypeId);
        form.setCheckInDate(arrival);
        form.setCheckOutDate(checkOut == null ? arrival.plusDays(1) : checkOut);
        form.setGuestCount(guests == null ? 1 : guests);
        populateNewBooking(form, model);
        return "staff/booking-new";
    }

    @PostMapping("/staff/bookings/new")
    public String createStaffBooking(@Valid @ModelAttribute("form") BookingForm form, BindingResult errors,
            @RequestParam(defaultValue = "false") boolean collectDepositNow,
            @RequestParam(required = false) Long depositReceived,
            @RequestParam(required = false) PaymentMethod depositMethod,
            Authentication auth, Model model, RedirectAttributes redirectAttributes) {
        if (errors.hasErrors()) {
            populateNewBooking(form, model);
            return "staff/booking-new";
        }
        if (collectDepositNow && (depositReceived == null || depositMethod == null)) {
            model.addAttribute("message", messageSource.getMessage(
                "staff.booking.new.deposit-required", null, Locale.forLanguageTag("vi")));
            populateNewBooking(form, model);
            return "staff/booking-new";
        }
        try {
            Booking booking = bookingService.createBooking(form, null, currentUser(auth),
                collectDepositNow ? depositReceived : null, collectDepositNow ? depositMethod : null);
            redirectAttributes.addFlashAttribute("successMessage", messageSource.getMessage(
                "staff.booking.new.created", null, Locale.forLanguageTag("vi")));
            return "redirect:/staff/bookings/" + booking.getCode();
        } catch (BusinessException ex) {
            model.addAttribute("message", ex.getMessage());
            populateNewBooking(form, model);
            return "staff/booking-new";
        }
    }

    @PostMapping("/staff/bookings/{code}/change-room")
    public String changeRoom(@PathVariable String code, @RequestParam Long roomId,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            bookingService.changeRoom(code, roomId, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", messageSource.getMessage(
                "staff.booking.change-room.success", null, Locale.forLanguageTag("vi")));
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/confirm-deposit")
    public String confirmDeposit(@PathVariable String code,
            @RequestParam long amount,
            @RequestParam com.staybook.staybook.payment.PaymentMethod method,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            paymentService.confirmDeposit(code, amount, method, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã xác nhận tiền cọc.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/reject-deposit")
    public String rejectDeposit(@PathVariable String code,
            @RequestParam(defaultValue = "Lễ tân từ chối tiền cọc") String reason,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            paymentService.rejectDeposit(code, reason, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã từ chối tiền cọc.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/check-in")
    public String checkIn(@PathVariable String code,
            @RequestParam(required = false) String idDocumentType,
            @RequestParam(required = false) String idDocumentLast4,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            bookingService.checkIn(code, idDocumentType, idDocumentLast4, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Nhận phòng thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/surcharges")
    public String addSurcharge(@PathVariable String code,
            @RequestParam String name,
            @RequestParam long amount,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            paymentService.addSurcharge(code, name, amount, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm phụ phí thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/payments")
    public String addPayment(@PathVariable String code,
            @RequestParam(defaultValue = "EXTRA_PAYMENT") com.staybook.staybook.payment.PaymentType type,
            @RequestParam long amount,
            @RequestParam com.staybook.staybook.payment.PaymentMethod method,
            @RequestParam(required = false) String note,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            paymentService.addPayment(code, type, amount, method, note, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage",
                type == com.staybook.staybook.payment.PaymentType.REFUND
                    ? "Đã ghi nhận hoàn tiền thành công." : "Đã ghi nhận thanh toán thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/check-out")
    public String checkOut(@PathVariable String code,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            bookingService.checkOut(code, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Trả phòng thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/cancel")
    public String cancel(@PathVariable String code,
            @RequestParam CancelCause cause,
            @RequestParam(required = false) String reason,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            bookingService.staffCancel(code, cause, reason, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đặt phòng thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/refund")
    public String refund(@PathVariable String code,
            @RequestParam long amount,
            @RequestParam com.staybook.staybook.payment.PaymentMethod method,
            @RequestParam(required = false) String note,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            paymentService.recordRefund(code, amount, method, note, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã ghi nhận hoàn tiền thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    @PostMapping("/staff/bookings/{code}/no-show")
    public String noShow(@PathVariable String code,
            Authentication auth, RedirectAttributes redirectAttributes) {
        try {
            bookingService.noShow(code, currentUser(auth));
            redirectAttributes.addFlashAttribute("successMessage", "Đã ghi nhận khách không đến.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/staff/bookings/" + code;
    }

    private void populateDetail(Model model, Booking booking) {
        model.addAttribute("booking", booking);
        model.addAttribute("nights", nights.findByBookingIdOrderByDateAsc(booking.getId()));
        model.addAttribute("payments", payments.findByBookingIdOrderByRecordedAtAsc(booking.getId()));
        model.addAttribute("surcharges", surcharges.findByBookingIdOrderByRecordedAtAsc(booking.getId()));
        model.addAttribute("events", events.findByBookingIdOrderByAtAsc(booking.getId()));
        model.addAttribute("ledger", paymentService.ledger(booking));
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        model.addAttribute("today", today);
        model.addAttribute("now", now);
        model.addAttribute("canCheckIn", booking.getStatus() == BookingStatus.CONFIRMED && !today.isBefore(booking.getCheckInDate()));
        model.addAttribute("canNoShow", booking.getStatus() == BookingStatus.CONFIRMED && !now.isBefore(booking.getCheckInDate().plusDays(1).atStartOfDay()));
        model.addAttribute("guestCancelRefund", bookingService.previewCancelRefund(booking, CancelCause.GUEST_REQUEST));
        model.addAttribute("facilityCancelRefund", bookingService.previewCancelRefund(booking, CancelCause.FACILITY_CANCEL));
    }

    private void populateNewBooking(BookingForm form, Model model) {
        LocalDate today = LocalDate.now(clock);
        boolean validSearch = form.getCheckInDate() != null && form.getCheckOutDate() != null
            && !form.getCheckInDate().isBefore(today) && form.getCheckInDate().isBefore(form.getCheckOutDate())
            && !form.getCheckOutDate().isAfter(form.getCheckInDate().plusDays(30))
            && form.getGuestCount() > 0;
        List<AvailabilityResult> results = validSearch
            ? availabilityService.findAvailable(form.getCheckInDate(), form.getCheckOutDate(), form.getGuestCount())
            : List.of();
        model.addAttribute("form", form);
        model.addAttribute("results", results);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        if (!validSearch) {
            model.addAttribute("searchMessage", messageSource.getMessage(
                "staff.booking.search.invalid", null, Locale.forLanguageTag("vi")));
            return;
        }
        AvailabilityResult selected = results.stream()
            .filter(result -> result.roomType().getId().equals(form.getRoomTypeId()))
            .findFirst().orElse(null);
        if (form.getRoomTypeId() != null && selected == null) {
            model.addAttribute("message", messageSource.getMessage(
                "staff.booking.search.unavailable", null, Locale.forLanguageTag("vi")));
        }
        if (selected != null) {
            model.addAttribute("selectedRoomType", selected.roomType());
            model.addAttribute("pricing", pricingService.calculate(selected.roomType(),
                form.getCheckInDate(), form.getCheckOutDate()));
            int refundHours = settingInteger("refund.hours", 48);
            LocalTime checkInTime = settingTime("checkin.time", LocalTime.of(14, 0));
            model.addAttribute("refundHours", refundHours);
            model.addAttribute("checkinTime", checkInTime);
            model.addAttribute("nearCheckIn", LocalDateTime.now(clock).plusHours(refundHours)
                .isAfter(form.getCheckInDate().atTime(checkInTime)));
        }
    }

    private int settingInteger(String key, int fallback) {
        return settings.findByKey(key).map(setting -> {
            try {
                return Integer.parseInt(setting.getValue());
            } catch (NumberFormatException exception) {
                throw new BusinessException("Cấu hình " + key + " không hợp lệ.");
            }
        }).orElse(fallback);
    }

    private LocalTime settingTime(String key, LocalTime fallback) {
        return settings.findByKey(key).map(setting -> {
            try {
                return LocalTime.parse(setting.getValue());
            } catch (java.time.format.DateTimeParseException exception) {
                throw new BusinessException("Cấu hình " + key + " không hợp lệ.");
            }
        }).orElse(fallback);
    }

    private User currentUser(Authentication auth) {
        return users.findByEmail(auth.getName())
            .orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản."));
    }
}
