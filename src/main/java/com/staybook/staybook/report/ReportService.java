package com.staybook.staybook.report;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.payment.PaymentReportEntry;
import com.staybook.staybook.payment.PaymentRepository;
import com.staybook.staybook.payment.PaymentType;
import com.staybook.staybook.room.Room;
import com.staybook.staybook.room.RoomBlock;
import com.staybook.staybook.room.RoomBlockRepository;
import com.staybook.staybook.room.RoomRepository;
import com.staybook.staybook.room.RoomStatus;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {
    private static final Set<BookingStatus> OCCUPIED_STATUSES = EnumSet.of(
        BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN, BookingStatus.CHECKED_OUT);
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MM/yyyy");

    private final BookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final RoomBlockRepository roomBlockRepository;
    private final PaymentRepository paymentRepository;
    private final MessageSource messageSource;

    public ReportService(BookingRepository bookingRepository, RoomRepository roomRepository,
                        RoomBlockRepository roomBlockRepository, PaymentRepository paymentRepository,
                        MessageSource messageSource) {
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.roomBlockRepository = roomBlockRepository;
        this.paymentRepository = paymentRepository;
        this.messageSource = messageSource;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public ReportSummary generate(LocalDate from, LocalDate to, User actor) {
        if (actor == null || actor.getRole() != Role.ADMIN) {
            throw new BusinessException(message("admin.reports.access-denied"));
        }
        if (from == null || to == null || from.isAfter(to)
                || ChronoUnit.DAYS.between(from, to) + 1 > 366) {
            throw new BusinessException(message("admin.reports.range.invalid"));
        }

        List<Booking> reportBookings = bookingRepository.findByCheckInDateBetween(from, to);
        List<Booking> occupiedBookings = bookingRepository.findOverlappingForRoomGrid(
            from, to.plusDays(1), OCCUPIED_STATUSES);
        List<Room> activeRooms = roomRepository.findByStatus(RoomStatus.ACTIVE);
        Map<LocalDate, Set<Long>> blockedRoomIds = blockedRoomsByDate(from, to);
        Map<LocalDate, Long> dailyRevenue = new HashMap<>();
        Map<YearMonth, Long> monthlyRevenue = new HashMap<>();
        for (PaymentReportEntry payment : paymentRepository.findReportEntries(
                from.atStartOfDay(), to.plusDays(1).atStartOfDay())) {
            long revenue = payment.type() == PaymentType.REFUND ? -payment.amount() : payment.amount();
            LocalDate date = payment.recordedAt().toLocalDate();
            dailyRevenue.merge(date, revenue, Long::sum);
            monthlyRevenue.merge(YearMonth.from(date), revenue, Long::sum);
        }

        List<DailyReportMetric> dailyMetrics = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            LocalDate reportDate = date;
            int available = (int) activeRooms.stream()
                .filter(room -> !blockedRoomIds.getOrDefault(reportDate, Set.of()).contains(room.getId()))
                .count();
            int occupied = (int) occupiedBookings.stream()
                .filter(booking -> !reportDate.isBefore(booking.getCheckInDate())
                    && reportDate.isBefore(booking.getCheckOutDate()))
                .map(booking -> booking.getRoom().getId())
                .distinct()
                .count();
            dailyMetrics.add(new DailyReportMetric(date, occupied, available,
                percentage(occupied, available), dailyRevenue.getOrDefault(date, 0L)));
        }

        EnumMap<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) counts.put(status, 0L);
        Map<String, Long> roomTypeCounts = new HashMap<>();
        long guestOnline = 0;
        long staffAssisted = 0;
        for (Booking booking : reportBookings) {
            counts.merge(booking.getStatus(), 1L, Long::sum);
            roomTypeCounts.merge(booking.getRoomType().getName(), 1L, Long::sum);
            if (booking.getSource() == BookingSource.GUEST_ONLINE) guestOnline++;
            else if (booking.getSource() == BookingSource.STAFF_ASSISTED) staffAssisted++;
        }

        long total = reportBookings.size();
        long cancelled = counts.get(BookingStatus.CANCELLED);
        long noShow = counts.get(BookingStatus.NO_SHOW);
        long expired = counts.get(BookingStatus.EXPIRED);
        List<BookingStatusMetric> statusMetrics = counts.entrySet().stream()
            .map(entry -> new BookingStatusMetric(entry.getKey(), statusLabel(entry.getKey()), entry.getValue()))
            .toList();
        var mostBooked = roomTypeCounts.entrySet().stream()
            .max(Map.Entry.comparingByValue()).orElse(null);
        List<MonthlyReportMetric> monthlyMetrics = new ArrayList<>();
        for (YearMonth month = YearMonth.from(from), lastMonth = YearMonth.from(to);
                !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            monthlyMetrics.add(new MonthlyReportMetric(month.format(MONTH_FORMAT),
                monthlyRevenue.getOrDefault(month, 0L)));
        }

        return new ReportSummary(dailyMetrics, monthlyMetrics, statusMetrics, total, cancelled, noShow,
            expired, percentage(cancelled, total), percentage(noShow, total), percentage(expired, total),
            mostBooked == null ? null : mostBooked.getKey(), mostBooked == null ? 0 : mostBooked.getValue(),
            guestOnline, staffAssisted, percentage(guestOnline, total), percentage(staffAssisted, total));
    }

    private Map<LocalDate, Set<Long>> blockedRoomsByDate(LocalDate from, LocalDate to) {
        Map<LocalDate, Set<Long>> blocked = new HashMap<>();
        for (RoomBlock roomBlock : roomBlockRepository.findOverlappingForRoomGrid(from, to)) {
            LocalDate first = roomBlock.getFromDate().isAfter(from) ? roomBlock.getFromDate() : from;
            LocalDate last = roomBlock.getToDate().isBefore(to) ? roomBlock.getToDate() : to;
            for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
                blocked.computeIfAbsent(date, ignored -> new HashSet<>()).add(roomBlock.getRoom().getId());
            }
        }
        return blocked;
    }

    private BigDecimal percentage(long part, long total) {
        if (total == 0) return BigDecimal.ZERO.setScale(1);
        return BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    private String statusLabel(BookingStatus status) {
        return messageSource.getMessage("admin.reports.status." + status.name(), null,
            LocaleContextHolder.getLocale());
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
