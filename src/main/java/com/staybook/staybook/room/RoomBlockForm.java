package com.staybook.staybook.room;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public class RoomBlockForm {
    @NotNull(message = "{admin.room-block.room.required}")
    private Long roomId;
    @NotNull(message = "{admin.room-block.date.required}")
    private LocalDate fromDate;
    @NotNull(message = "{admin.room-block.date.required}")
    private LocalDate toDate;
    @NotBlank(message = "{admin.room-block.reason.required}")
    @Size(max = 255, message = "{admin.room-block.reason.size}")
    private String reason;

    public Long getRoomId() { return roomId; }
    public void setRoomId(Long roomId) { this.roomId = roomId; }
    public LocalDate getFromDate() { return fromDate; }
    public void setFromDate(LocalDate fromDate) { this.fromDate = fromDate; }
    public LocalDate getToDate() { return toDate; }
    public void setToDate(LocalDate toDate) { this.toDate = toDate; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
