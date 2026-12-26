package com.staybook.staybook.setting;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingAdminService {
    private final SettingRepository settingRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final MessageSource messageSource;

    public SettingAdminService(SettingRepository settingRepository, UserRepository userRepository,
                               AuditService auditService, MessageSource messageSource) {
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.messageSource = messageSource;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public SettingForm load() {
        SettingForm form = new SettingForm();
        form.setDepositPercent(readInteger("deposit.percent", 30));
        form.setHoldMinutes(readInteger("hold.minutes", 30));
        form.setRefundHours(readInteger("refund.hours", 48));
        form.setCheckinTime(readValue("checkin.time", "14:00"));
        form.setCheckoutTime(readValue("checkout.time", "12:00"));
        form.setHotelName(readValue("hotel.name", ""));
        form.setHotelAddress(readValue("hotel.address", ""));
        form.setHotelPhone(readValue("hotel.phone", ""));
        form.setBankName(readValue("bank.name", ""));
        form.setBankAccount(readValue("bank.account", ""));
        form.setBankHolder(readValue("bank.holder", ""));
        return form;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void save(SettingForm form) {
        validate(form);
        Map<String, String> values = new LinkedHashMap<>();
        values.put("deposit.percent", form.getDepositPercent().toString());
        values.put("hold.minutes", form.getHoldMinutes().toString());
        values.put("refund.hours", form.getRefundHours().toString());
        values.put("checkin.time", form.getCheckinTime().trim());
        values.put("checkout.time", form.getCheckoutTime().trim());
        values.put("hotel.name", form.getHotelName().trim());
        values.put("hotel.address", form.getHotelAddress().trim());
        values.put("hotel.phone", form.getHotelPhone().trim());
        values.put("bank.name", form.getBankName().trim());
        values.put("bank.account", form.getBankAccount().trim());
        values.put("bank.holder", form.getBankHolder().trim());

        List<String> changedKeys = new ArrayList<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            Setting setting = settingRepository.findByKey(entry.getKey()).orElse(null);
            if (setting == null) {
                settingRepository.save(new Setting(entry.getKey(), entry.getValue()));
                changedKeys.add(entry.getKey());
            } else if (!entry.getValue().equals(setting.getValue())) {
                setting.setValue(entry.getValue());
                changedKeys.add(entry.getKey());
            }
        }
        if (!changedKeys.isEmpty()) {
            User actor = currentAdmin();
            auditService.record(actor, "SETTINGS_UPDATED", "SETTING", null,
                message("admin.audit.settings.updated", String.join(", ", changedKeys)));
        }
    }

    private String readValue(String key, String defaultValue) {
        return settingRepository.findByKey(key).map(Setting::getValue).orElse(defaultValue);
    }

    private Integer readInteger(String key, int defaultValue) {
        try {
            return Integer.valueOf(readValue(key, Integer.toString(defaultValue)));
        } catch (NumberFormatException exception) {
            throw new BusinessException(message("admin.settings.bad-existing-value", key));
        }
    }

    private void validate(SettingForm form) {
        if (form == null || form.getDepositPercent() == null
                || form.getDepositPercent() < 1 || form.getDepositPercent() > 100
                || form.getHoldMinutes() == null || form.getHoldMinutes() < 1
                || form.getRefundHours() == null || form.getRefundHours() < 0
                || blankOrTooLong(form.getCheckinTime(), 5) || blankOrTooLong(form.getCheckoutTime(), 5)
                || !isTime(form.getCheckinTime()) || !isTime(form.getCheckoutTime())
                || blankOrTooLong(form.getHotelName(), 100) || blankOrTooLong(form.getHotelAddress(), 500)
                || blankOrTooLong(form.getHotelPhone(), 20) || blankOrTooLong(form.getBankName(), 100)
                || blankOrTooLong(form.getBankAccount(), 100) || blankOrTooLong(form.getBankHolder(), 100)) {
            throw new BusinessException(message("admin.settings.invalid"));
        }
    }

    private static boolean blankOrTooLong(String value, int maxLength) {
        return value == null || value.isBlank() || value.length() > maxLength;
    }

    private static boolean isTime(String value) {
        try {
            java.time.LocalTime.parse(value);
            return true;
        } catch (java.time.format.DateTimeParseException exception) {
            return false;
        }
    }

    private User currentAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException(message("admin.settings.access-denied"));
        }
        return userRepository.findByEmail(authentication.getName())
            .orElseThrow(() -> new AccessDeniedException(message("admin.settings.user-not-found")));
    }

    private String message(String key, Object... args) {
        return messageSource.getMessage(key, args, key, LocaleContextHolder.getLocale());
    }
}
