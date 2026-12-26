package com.staybook.staybook.room;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public class SeasonPriceForm {
    @NotNull(message = "{admin.season.type.required}")
    private Long roomTypeId;
    @NotBlank(message = "{admin.season.name.required}")
    @Size(max = 100, message = "{admin.season.name.size}")
    private String name;
    @NotNull(message = "{admin.season.date.required}")
    private LocalDate fromDate;
    @NotNull(message = "{admin.season.date.required}")
    private LocalDate toDate;
    @Min(value = 1, message = "{admin.season.price.min}")
    private long basePrice;

    public Long getRoomTypeId() { return roomTypeId; }
    public void setRoomTypeId(Long roomTypeId) { this.roomTypeId = roomTypeId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public LocalDate getFromDate() { return fromDate; }
    public void setFromDate(LocalDate fromDate) { this.fromDate = fromDate; }
    public LocalDate getToDate() { return toDate; }
    public void setToDate(LocalDate toDate) { this.toDate = toDate; }
    public long getBasePrice() { return basePrice; }
    public void setBasePrice(long basePrice) { this.basePrice = basePrice; }

    public static SeasonPriceForm from(SeasonPrice season) {
        SeasonPriceForm form = new SeasonPriceForm();
        form.setRoomTypeId(season.getRoomType().getId());
        form.setName(season.getName());
        form.setFromDate(season.getFromDate());
        form.setToDate(season.getToDate());
        form.setBasePrice(season.getBasePrice());
        return form;
    }
}
