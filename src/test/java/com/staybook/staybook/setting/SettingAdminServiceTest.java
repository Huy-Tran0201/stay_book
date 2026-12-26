package com.staybook.staybook.setting;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

class SettingAdminServiceTest {
    @AfterEach
    void clearLocale() {
        LocaleContextHolder.resetLocaleContext();
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsInvalidDepositPercentBeforeWritingSettings() {
        SettingRepository settings = mock(SettingRepository.class);
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("admin.settings.invalid", Locale.ROOT, "Thông tin cài đặt không hợp lệ.");
        LocaleContextHolder.setLocale(Locale.ROOT);
        SettingAdminService service = new SettingAdminService(settings, mock(UserRepository.class),
            mock(AuditService.class), messages);
        SettingForm form = new SettingForm();
        form.setDepositPercent(101);
        form.setHoldMinutes(30);
        form.setRefundHours(48);
        form.setCheckinTime("14:00");
        form.setCheckoutTime("12:00");
        form.setHotelName("StayBook");
        form.setHotelAddress("Địa chỉ");
        form.setHotelPhone("0900000000");
        form.setBankName("Ngân hàng");
        form.setBankAccount("123456");
        form.setBankHolder("STAYBOOK");

        assertThrows(BusinessException.class, () -> service.save(form));
        verifyNoInteractions(settings);
    }

    @Test
    void recordsAuditWhenPricingOrPolicySettingChanges() {
        SettingRepository settings = mock(SettingRepository.class);
        Map<String, String> values = Map.ofEntries(
            Map.entry("deposit.percent", "30"),
            Map.entry("hold.minutes", "30"),
            Map.entry("refund.hours", "48"),
            Map.entry("checkin.time", "14:00"),
            Map.entry("checkout.time", "12:00"),
            Map.entry("hotel.name", "StayBook"),
            Map.entry("hotel.address", "Địa chỉ"),
            Map.entry("hotel.phone", "0900000000"),
            Map.entry("bank.name", "Ngân hàng"),
            Map.entry("bank.account", "123456"),
            Map.entry("bank.holder", "STAYBOOK"));
        when(settings.findByKey(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            return Optional.of(new Setting(key, values.get(key)));
        });
        UserRepository users = mock(UserRepository.class);
        User admin = mock(User.class);
        when(users.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            "admin@example.test", "n/a", java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("admin.audit.settings.updated", Locale.ROOT, "Thay đổi cấu hình: {0}.");
        LocaleContextHolder.setLocale(Locale.ROOT);
        AuditService audit = mock(AuditService.class);
        SettingAdminService service = new SettingAdminService(settings, users, audit, messages);
        SettingForm form = validForm();
        form.setDepositPercent(35);

        service.save(form);

        verify(audit).record(admin, "SETTINGS_UPDATED", "SETTING", null,
            "Thay đổi cấu hình: deposit.percent.");
    }

    private SettingForm validForm() {
        SettingForm form = new SettingForm();
        form.setDepositPercent(30);
        form.setHoldMinutes(30);
        form.setRefundHours(48);
        form.setCheckinTime("14:00");
        form.setCheckoutTime("12:00");
        form.setHotelName("StayBook");
        form.setHotelAddress("Địa chỉ");
        form.setHotelPhone("0900000000");
        form.setBankName("Ngân hàng");
        form.setBankAccount("123456");
        form.setBankHolder("STAYBOOK");
        return form;
    }
}
