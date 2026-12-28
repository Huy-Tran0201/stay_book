package com.staybook.staybook.notification;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.setting.SettingRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ScheduledFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.MessageSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class EmailServiceTest {
    @Mock JavaMailSender mailSender;
    @Mock TaskScheduler taskScheduler;
    @Mock MessageSource messageSource;
    @Mock SettingRepository settingRepository;
    @Mock AuditService auditService;

    @Test
    void smtpFailureIsRetriedAndAuditedWithoutRollingBackCommittedWork() throws Exception {
        Booking booking = mock(Booking.class);
        when(booking.getGuestEmail()).thenReturn("guest@test.local");
        when(booking.getCode()).thenReturn("BK-TEST");
        when(booking.getId()).thenReturn(7L);
        when(booking.getGuestName()).thenReturn("Khách");
        when(booking.getCheckInDate()).thenReturn(LocalDate.of(2026, 12, 30));
        when(booking.getCheckOutDate()).thenReturn(LocalDate.of(2027, 1, 2));
        when(booking.getTotalRoomAmount()).thenReturn(1_500_000L);
        when(booking.getHoldExpiresAt()).thenReturn(LocalDateTime.of(2026, 12, 26, 12, 30));
        when(settingRepository.findByKey(anyString())).thenReturn(Optional.empty());
        when(messageSource.getMessage(anyString(), nullable(Object[].class), any(Locale.class)))
            .thenAnswer(invocation -> "booking.policy.detail".equals(invocation.getArgument(0, String.class))
                ? "Chính sách: Thông báo" : "Thông báo");
        when(mailSender.createMimeMessage())
            .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(MimeMessage.class));
        when(taskScheduler.schedule(any(Runnable.class), any(Instant.class)))
            .thenAnswer(invocation -> {
                invocation.<Runnable>getArgument(0).run();
                return mock(ScheduledFuture.class);
            });

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        ResourceBundleMessageSource templateMessages = new ResourceBundleMessageSource();
        templateMessages.setBasename("messages");
        templateMessages.setDefaultEncoding("UTF-8");
        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        templateEngine.setMessageSource(templateMessages);

        EmailService service = new EmailService(mailSender, templateEngine, taskScheduler,
            messageSource, settingRepository, auditService, "sender@test.local", "app-password");
        DriverManagerDataSource dataSource =
            new DriverManagerDataSource("jdbc:h2:mem:email-delivery-test;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("create table delivery_test (id integer primary key)");
        TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        assertThatCode(() -> transaction.execute(status -> {
            jdbc.update("insert into delivery_test (id) values (1)");
            service.sendBookingReceived(booking);
            return null;
        })).doesNotThrowAnyException();

        org.mockito.ArgumentCaptor<MimeMessage> sentMessages =
            org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(4)).send(sentMessages.capture());
        String body = (String) sentMessages.getAllValues().get(0).getContent();
        assertThat(body).contains("BK-TEST", "30/12/2026", "02/01/2027",
            "1.500.000 ₫", "Thời hạn giữ chỗ", "Chính sách: Thông báo");
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
            "select count(*) from delivery_test", Integer.class)).isEqualTo(1);
        verify(auditService).record(null, "EMAIL_DELIVERY_FAILED", "BOOKING", 7L,
            "Không gửi được email \"Thông báo\" (BK-TEST) sau 4 lần thử.");
    }

    @Test
    void missingSmtpConfigDoesNotLogEmailOrBody(CapturedOutput output) {
        Booking booking = mock(Booking.class);
        when(booking.getGuestEmail()).thenReturn("secret-guest@test.local");
        when(booking.getCode()).thenReturn("BK-LOGTEST");
        when(booking.getId()).thenReturn(9L);
        when(booking.getGuestName()).thenReturn("Nguyễn Văn Bí Mật");
        when(booking.getCheckInDate()).thenReturn(LocalDate.of(2026, 12, 30));
        when(booking.getCheckOutDate()).thenReturn(LocalDate.of(2027, 1, 2));
        when(booking.getTotalRoomAmount()).thenReturn(1_500_000L);
        when(settingRepository.findByKey(anyString())).thenReturn(Optional.empty());
        when(messageSource.getMessage(anyString(), nullable(Object[].class), any(Locale.class)))
            .thenReturn("Thông báo");
        when(taskScheduler.schedule(any(Runnable.class), any(Instant.class)))
            .thenAnswer(invocation -> {
                invocation.<Runnable>getArgument(0).run();
                return mock(ScheduledFuture.class);
            });
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        SpringTemplateEngine templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);

        EmailService service = new EmailService(mailSender, templateEngine, taskScheduler,
            messageSource, settingRepository, auditService, "", "");
        service.sendBookingReceived(booking);

        assertThat(output.getOut()).contains("BK-LOGTEST")
            .doesNotContain("secret-guest@test.local", "Nguyễn Văn Bí Mật");
    }
}
