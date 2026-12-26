package com.staybook.staybook.notification;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.common.util.MoneyFormat;
import com.staybook.staybook.setting.SettingRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final int MAX_RETRIES = 3;
    private static final Duration RETRY_DELAY = Duration.ofMinutes(5);
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final TaskScheduler taskScheduler;
    private final MessageSource messageSource;
    private final SettingRepository settingRepository;
    private final AuditService auditService;
    private final String username;
    private final String password;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine, TaskScheduler taskScheduler,
            MessageSource messageSource, SettingRepository settingRepository, AuditService auditService,
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.taskScheduler = taskScheduler;
        this.messageSource = messageSource;
        this.settingRepository = settingRepository;
        this.auditService = auditService;
        this.username = username;
        this.password = password;
    }

    public void sendBookingReceived(Booking booking) {
        enqueue(booking, "received");
    }

    public void sendDepositConfirmed(Booking booking) {
        enqueue(booking, "confirmed");
    }

    public void sendBookingCancelled(Booking booking) {
        enqueue(booking, "cancelled");
    }

    public void sendBookingExpired(Booking booking) {
        enqueue(booking, "expired");
    }

    public void sendCheckInReminder(Booking booking) {
        enqueue(booking, "reminder");
    }

    public void sendPasswordReset(String email, String token) {
        if (email == null || email.isBlank()) {
            return;
        }
        try {
            String subject = messageSource.getMessage("email.password-reset.subject", null, VIETNAMESE);
            String body = messageSource.getMessage("email.password-reset.message",
                new Object[] {token}, VIETNAMESE);
            enqueue(new EmailDelivery(null, "password reset", email, subject, body, false, "EMAIL", null));
        } catch (RuntimeException ex) {
            log.error("Không thể chuẩn bị email đặt lại mật khẩu cho {}: {}", email, ex.getMessage(), ex);
        }
    }

    private void enqueue(Booking booking, String type) {
        if (booking == null || recipient(booking) == null) {
            return;
        }
        try {
            EmailData data = snapshot(booking, type);
            enqueue(new EmailDelivery(data.bookingId(), data.code(), data.to(), data.subject(),
                null, true, "BOOKING", data));
        } catch (RuntimeException ex) {
            log.error("Không thể chuẩn bị email {} cho đặt phòng {}: {}",
                type, booking.getCode(), ex.getMessage(), ex);
        }
    }

    private void enqueue(EmailDelivery data) {
        Runnable send = () -> attempt(data, 0);
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    scheduleInitial(send, data);
                }
            });
        } else {
            scheduleInitial(send, data);
        }
    }

    private EmailData snapshot(Booking booking, String type) {
        long refundHours = settingRepository.findByKey("refund.hours")
            .map(setting -> Long.parseLong(setting.getValue())).orElse(48L);
        LocalTime checkInTime = settingRepository.findByKey("checkin.time")
            .map(setting -> LocalTime.parse(setting.getValue())).orElse(LocalTime.of(14, 0));
        String policy = messageSource.getMessage("booking.policy.detail",
            new Object[] {refundHours, checkInTime}, VIETNAMESE);
        String prefix = "email.booking." + type;
        return new EmailData(booking.getId(), booking.getCode(), recipient(booking),
            booking.getGuestName(),
            messageSource.getMessage(prefix + ".subject", null, VIETNAMESE),
            messageSource.getMessage(prefix + ".title", null, VIETNAMESE),
            messageSource.getMessage(prefix + ".message", null, VIETNAMESE),
            booking.getCheckInDate().format(DATE_FORMAT), booking.getCheckOutDate().format(DATE_FORMAT),
            MoneyFormat.formatWithUnit(booking.getTotalRoomAmount()), policy,
            format(booking.getHoldExpiresAt(), DATE_TIME_FORMAT),
            booking.getRefundEligibleAmount() > 0
                ? MoneyFormat.formatWithUnit(booking.getRefundEligibleAmount()) : null);
    }

    private void schedule(Runnable task, Instant at) {
        if (taskScheduler.schedule(task, at) == null) {
            throw new IllegalStateException("Không thể lên lịch gửi email.");
        }
    }

    private void scheduleInitial(Runnable send, EmailDelivery data) {
        try {
            schedule(send, Instant.now());
        } catch (RuntimeException ex) {
            log.error("Không thể lên lịch gửi email {}: {}", data.reference(), ex.getMessage(), ex);
            auditFailure(data, 0);
        }
    }

    private void attempt(EmailDelivery data, int retries) {
        try {
            String content = data.bookingEmail() == null ? data.body() : render(data.bookingEmail());
            if (username.isBlank() || password.isBlank()) {
                log.info("Email chưa cấu hình SMTP; gửi tới {} | {} | {}",
                    data.to(), data.subject(), "EMAIL".equals(data.targetType())
                        ? "Nội dung chứa mã đặt lại mật khẩu (đã ẩn)." : content);
                return;
            }
            var message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(username);
            helper.setTo(data.to());
            helper.setSubject(data.subject());
            helper.setText(content, data.html());
            mailSender.send(message);
        } catch (Exception ex) {
            if (retries < MAX_RETRIES) {
                log.warn("Gửi email {} thất bại, sẽ thử lại lần {}: {}",
                    data.reference(), retries + 1, ex.getMessage());
                try {
                    schedule(() -> attempt(data, retries + 1), Instant.now().plus(RETRY_DELAY));
                } catch (RuntimeException scheduleException) {
                    log.error("Không thể lên lịch thử lại email {}: {}",
                        data.reference(), scheduleException.getMessage(), scheduleException);
                    auditFailure(data, retries + 1);
                }
                return;
            }
            log.error("Không gửi được email {} sau {} lần thử: {}",
                data.reference(), retries + 1, ex.getMessage(), ex);
            auditFailure(data, retries + 1);
        }
    }

    private void auditFailure(EmailDelivery data, int attempts) {
        try {
            auditService.record(null, "EMAIL_DELIVERY_FAILED", data.targetType(), data.bookingId(),
                "Không gửi được email \"" + data.subject() + "\" (" + data.reference()
                    + ") sau " + attempts + " lần thử.");
        } catch (RuntimeException auditException) {
            log.error("Không ghi được AuditLog cho email {}: {}",
                data.reference(), auditException.getMessage(), auditException);
        }
    }

    private String render(EmailData data) {
        Context context = new Context(VIETNAMESE);
        context.setVariable("email", data);
        return templateEngine.process("notification/booking-email", context);
    }

    private static String format(LocalDateTime value, DateTimeFormatter formatter) {
        return value == null ? null : value.format(formatter);
    }

    private static String recipient(Booking booking) {
        String email = booking.getGuestEmail();
        if (email == null || email.isBlank()) {
            email = booking.getUser() == null ? null : booking.getUser().getEmail();
        }
        return email == null || email.isBlank() ? null : email;
    }

    private record EmailData(Long bookingId, String code, String to, String guestName, String subject,
            String title, String message, String checkIn, String checkOut, String total, String policy,
            String holdExpiresAt, String refundAmount) {}

    private record EmailDelivery(Long bookingId, String reference, String to, String subject, String body,
            boolean html, String targetType, EmailData bookingEmail) {}
}
