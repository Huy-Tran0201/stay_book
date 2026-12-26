package com.staybook.staybook.setting;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class SettingForm {
    @NotNull(message = "{admin.settings.deposit.required}")
    @Min(value = 1, message = "{admin.settings.deposit.range}")
    @Max(value = 100, message = "{admin.settings.deposit.range}")
    private Integer depositPercent;
    @NotNull(message = "{admin.settings.hold.required}")
    @Min(value = 1, message = "{admin.settings.hold.min}")
    private Integer holdMinutes;
    @NotNull(message = "{admin.settings.refund.required}")
    @Min(value = 0, message = "{admin.settings.refund.min}")
    private Integer refundHours;
    @NotBlank(message = "{admin.settings.time.required}")
    @Pattern(regexp = "^(?:[01][0-9]|2[0-3]):[0-5][0-9]$", message = "{admin.settings.time.format}")
    private String checkinTime;
    @NotBlank(message = "{admin.settings.time.required}")
    @Pattern(regexp = "^(?:[01][0-9]|2[0-3]):[0-5][0-9]$", message = "{admin.settings.time.format}")
    private String checkoutTime;
    @NotBlank(message = "{admin.settings.hotel.required}")
    @Size(max = 100, message = "{admin.settings.hotel.name.size}")
    private String hotelName;
    @NotBlank(message = "{admin.settings.hotel.required}")
    @Size(max = 500, message = "{admin.settings.hotel.address.size}")
    private String hotelAddress;
    @NotBlank(message = "{admin.settings.hotel.required}")
    @Size(max = 20, message = "{admin.settings.hotel.phone.size}")
    private String hotelPhone;
    @NotBlank(message = "{admin.settings.bank.required}")
    @Size(max = 100, message = "{admin.settings.bank.size}")
    private String bankName;
    @NotBlank(message = "{admin.settings.bank.required}")
    @Size(max = 100, message = "{admin.settings.bank.size}")
    private String bankAccount;
    @NotBlank(message = "{admin.settings.bank.required}")
    @Size(max = 100, message = "{admin.settings.bank.size}")
    private String bankHolder;

    public Integer getDepositPercent() { return depositPercent; }
    public void setDepositPercent(Integer depositPercent) { this.depositPercent = depositPercent; }
    public Integer getHoldMinutes() { return holdMinutes; }
    public void setHoldMinutes(Integer holdMinutes) { this.holdMinutes = holdMinutes; }
    public Integer getRefundHours() { return refundHours; }
    public void setRefundHours(Integer refundHours) { this.refundHours = refundHours; }
    public String getCheckinTime() { return checkinTime; }
    public void setCheckinTime(String checkinTime) { this.checkinTime = checkinTime; }
    public String getCheckoutTime() { return checkoutTime; }
    public void setCheckoutTime(String checkoutTime) { this.checkoutTime = checkoutTime; }
    public String getHotelName() { return hotelName; }
    public void setHotelName(String hotelName) { this.hotelName = hotelName; }
    public String getHotelAddress() { return hotelAddress; }
    public void setHotelAddress(String hotelAddress) { this.hotelAddress = hotelAddress; }
    public String getHotelPhone() { return hotelPhone; }
    public void setHotelPhone(String hotelPhone) { this.hotelPhone = hotelPhone; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public String getBankAccount() { return bankAccount; }
    public void setBankAccount(String bankAccount) { this.bankAccount = bankAccount; }
    public String getBankHolder() { return bankHolder; }
    public void setBankHolder(String bankHolder) { this.bankHolder = bankHolder; }
}
