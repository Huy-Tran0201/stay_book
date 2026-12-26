package com.staybook.staybook.scheduler;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.notification.EmailService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class CheckInReminderJob {
    private final BookingRepository bookingRepository;
    private final EmailService emailService;
    private final Clock clock;

    public CheckInReminderJob(BookingRepository bookingRepository, EmailService emailService, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.emailService = emailService;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void run() {
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        LocalDateTime sentAt = LocalDateTime.now(clock);
        List<Booking> reminders = bookingRepository.findRemindersToSend(BookingStatus.CONFIRMED, tomorrow);
        for (Booking booking : reminders) {
            booking.setReminderSentAt(sentAt);
            emailService.sendCheckInReminder(booking);
        }
    }
}
