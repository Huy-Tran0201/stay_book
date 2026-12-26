package com.staybook.staybook.setting;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.staybook.staybook.audit.AuditLogRepository;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import com.staybook.staybook.user.UserStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminConfigurationPagesTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private AuditLogRepository auditLogs;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Clock clock;

    @Test
    @WithMockUser(roles = "ADMIN")
    void rendersSeasonRoomBlockAndSettingsPages() throws Exception {
        mockMvc.perform(get("/admin/seasons"))
            .andExpect(status().isOk())
            .andExpect(view().name("admin/seasons"));
        mockMvc.perform(get("/admin/room-blocks"))
            .andExpect(status().isOk())
            .andExpect(view().name("admin/room-blocks"));
        mockMvc.perform(get("/admin/settings"))
            .andExpect(status().isOk())
            .andExpect(view().name("admin/settings"));
    }

    @Test
    @WithMockUser(username = "audit-admin@staybook.local", roles = "ADMIN")
    void persistsAuditLogWhenSettingsAreChanged() throws Exception {
        users.save(new User("Audit Admin", "audit-admin@staybook.local", "0900000000",
            passwordEncoder.encode("Staybook@123"), Role.ADMIN, UserStatus.ACTIVE, LocalDateTime.now(clock)));
        long auditCount = auditLogs.count();

        mockMvc.perform(post("/admin/settings")
                .with(csrf())
                .param("depositPercent", "31")
                .param("holdMinutes", "30")
                .param("refundHours", "48")
                .param("checkinTime", "14:00")
                .param("checkoutTime", "12:00")
                .param("hotelName", "StayBook")
                .param("hotelAddress", "Địa chỉ")
                .param("hotelPhone", "0900000000")
                .param("bankName", "Ngân hàng")
                .param("bankAccount", "123456")
                .param("bankHolder", "STAYBOOK"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/admin/settings"));

        org.junit.jupiter.api.Assertions.assertEquals(auditCount + 1, auditLogs.count());
    }
}
