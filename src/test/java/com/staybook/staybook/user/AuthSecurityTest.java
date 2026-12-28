package com.staybook.staybook.user;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.staybook.staybook.audit.AuditLogRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AuthSecurityTest.TestClockConfiguration.class)
class AuthSecurityTest {
    private static final String EMAIL = "auth-test@staybook.local";
    private static final String PASSWORD = "Staybook@123";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MutableClock clock;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private com.staybook.staybook.room.RoomAdminService roomAdminService;
    @Autowired private com.staybook.staybook.booking.BookingRepository bookingRepository;
    @Autowired private com.staybook.staybook.room.RoomTypeRepository roomTypeRepository;
    @Autowired private com.staybook.staybook.room.RoomRepository roomRepository;

    @BeforeEach
    void setUp() {
        passwordResetTokenRepository.deleteAll();
        auditLogRepository.deleteAll();
        userRepository.deleteAll();
        userRepository.save(new User("Guest Test", EMAIL, "0901234567",
            passwordEncoder.encode(PASSWORD), Role.GUEST, UserStatus.ACTIVE,
            clock.instant().atZone(clock.getZone()).toLocalDateTime()));
    }

    @Test
    @WithMockUser(username = EMAIL, roles = "GUEST")
    void guestCannotAccessStaffOrAdmin() throws Exception {
        mockMvc.perform(get("/staff/today")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/reports")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "staff@staybook.local", roles = "STAFF")
    void staffCannotAccessAdmin() throws Exception {
        mockMvc.perform(get("/admin/reports")).andExpect(status().isForbidden());
    }

    @Test
    void postWithoutCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/login")
                .param("username", EMAIL)
                .param("password", PASSWORD))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/error/403").with(csrf()))
            .andExpect(status().isForbidden())
            .andExpect(view().name("error/403"));
    }

    @Test
    @WithMockUser(username = EMAIL, roles = "GUEST")
    void unknownUrlRenders404() throws Exception {
        mockMvc.perform(get("/khong-ton-tai"))
            .andExpect(status().isNotFound())
            .andExpect(view().name("error/404"));
    }

    @Test
    void fiveWrongPasswordsTemporarilyLockAccount() throws Exception {
        for (int attempt = 1; attempt <= 5; attempt++) {
            mockMvc.perform(post("/login")
                    .param("username", EMAIL)
                    .param("password", "wrong-password")
                    .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(attempt == 5 ? "/login?locked" : "/login?error"));
        }

        User locked = userRepository.findByEmail(EMAIL).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserStatus.TEMP_LOCKED, locked.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(5, locked.getFailedLoginCount());

        mockMvc.perform(post("/login")
                .param("username", EMAIL)
                .param("password", PASSWORD)
                .with(csrf()))
            .andExpect(redirectedUrl("/login?locked"));

        clock.advanceSeconds(15 * 60);
        mockMvc.perform(post("/login")
                .param("username", EMAIL)
                .param("password", PASSWORD)
                .with(csrf()))
            .andExpect(redirectedUrl("/"));

        User unlocked = userRepository.findByEmail(EMAIL).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserStatus.ACTIVE, unlocked.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(0, unlocked.getFailedLoginCount());
    }

    @Test
    void successfulLoginClearsPreviousFailures() throws Exception {
        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        user.setFailedLoginCount(2);
        userRepository.save(user);

        mockMvc.perform(post("/login")
                .param("username", EMAIL)
                .param("password", PASSWORD)
                .with(csrf()))
            .andExpect(redirectedUrl("/"));

        User reset = userRepository.findByEmail(EMAIL).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(0, reset.getFailedLoginCount());
    }

    @Test
    void permanentlyLockedAccountIsNotDowngradedToTempLocked() throws Exception {
        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        user.setStatus(UserStatus.LOCKED);
        userRepository.save(user);

        for (int attempt = 1; attempt <= 5; attempt++) {
            mockMvc.perform(post("/login")
                    .param("username", EMAIL)
                    .param("password", "wrong-password")
                    .with(csrf()))
                .andExpect(redirectedUrl("/login?locked"));
        }

        clock.advanceSeconds(15 * 60);
        User stillLocked = userRepository.findByEmail(EMAIL).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(UserStatus.LOCKED, stillLocked.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(0, stillLocked.getFailedLoginCount());
    }

    @Test
    void passwordResetRejectsShortPasswordAndInvalidPageWorksWithoutToken() throws Exception {
        User user = userRepository.findByEmail(EMAIL).orElseThrow();
        String raw = "valid-reset-token-123456";
        passwordResetTokenRepository.save(new PasswordResetToken(
            user, PasswordResetService.hash(raw),
            clock.instant().atZone(clock.getZone()).toLocalDateTime().plusMinutes(30)));

        mockMvc.perform(post("/reset-password")
                .param("token", raw)
                .param("password", "short")
                .with(csrf()))
            .andExpect(redirectedUrl("/reset-password?invalid"));

        mockMvc.perform(get("/reset-password").param("invalid", ""))
            .andExpect(status().isOk())
            .andExpect(view().name("public/reset-password"));

        org.junit.jupiter.api.Assertions.assertTrue(
            passwordResetTokenRepository.findByTokenHash(PasswordResetService.hash(raw))
                .orElseThrow().getUsedAt() == null);
    }

    @Test
    @WithMockUser(username = "staff@staybook.local", roles = "STAFF")
    void staffCannotInvokeRoomAdminServiceDirectly() {
        org.junit.jupiter.api.Assertions.assertThrows(
            org.springframework.security.access.AccessDeniedException.class,
            () -> roomAdminService.deactivateRoomType(1L));
    }

    @Test
    @WithMockUser(username = EMAIL, roles = "GUEST")
    void guestCannotViewAnotherGuestsPaymentPage() throws Exception {
        User other = userRepository.save(new User("Other Guest", "other@staybook.local", "0909999999",
            passwordEncoder.encode(PASSWORD), Role.GUEST, UserStatus.ACTIVE,
            clock.instant().atZone(clock.getZone()).toLocalDateTime()));
        var type = roomTypeRepository.save(new com.staybook.staybook.room.RoomType(
            "SecType-" + System.nanoTime(), 2, 500_000L, com.staybook.staybook.room.RoomTypeStatus.ACTIVE));
        var room = roomRepository.save(new com.staybook.staybook.room.Room(
            "S" + (System.nanoTime() % 10000), 1, type, com.staybook.staybook.room.RoomStatus.ACTIVE));
        var now = clock.instant().atZone(clock.getZone()).toLocalDateTime();
        var booking = new com.staybook.staybook.booking.Booking(
            "BK-SEC-" + (System.nanoTime() % 100000), "Other Guest", "0909999999",
            type, room, now.toLocalDate(), now.toLocalDate().plusDays(1),
            500_000L, 150_000L, com.staybook.staybook.booking.BookingStatus.PENDING_DEPOSIT,
            com.staybook.staybook.booking.BookingSource.GUEST_ONLINE, now);
        booking.setUser(other);
        booking = bookingRepository.save(booking);
        try {
            mockMvc.perform(get("/booking/" + booking.getCode() + "/payment"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"))
                .andExpect(model().attribute("message", "Không tìm thấy đặt phòng."));
        } finally {
            bookingRepository.delete(booking);
            roomRepository.delete(room);
            roomTypeRepository.delete(type);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfiguration {
        @Bean("testClock")
        @Primary
        MutableClock clock() {
            return new MutableClock(Instant.parse("2026-11-09T09:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    static final class MutableClock extends Clock {
        private Instant current;
        private final ZoneId zone;

        MutableClock(Instant current, ZoneId zone) {
            this.current = current;
            this.zone = zone;
        }

        void advanceSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return new MutableClock(current, zone); }
        @Override public Instant instant() { return current; }
    }
}
