package com.staybook.staybook.room;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.common.exception.BusinessException;
import java.util.List;

public class RoomBlockConflictException extends BusinessException {
    private final List<Booking> affectedBookings;

    public RoomBlockConflictException(List<Booking> affectedBookings, String message) {
        super(message);
        this.affectedBookings = List.copyOf(affectedBookings);
    }

    public List<Booking> getAffectedBookings() {
        return affectedBookings;
    }
}
