package com.staybook.staybook.room;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.util.EnumSet;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomBlockAdminService {
    private static final EnumSet<BookingStatus> HOLDS_ROOM = EnumSet.of(
        BookingStatus.PENDING_DEPOSIT, BookingStatus.AWAITING_CONFIRMATION,
        BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN);
    private final RoomBlockRepository blockRepository;
    private final RoomRepository roomRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final MessageSource messageSource;

    public RoomBlockAdminService(RoomBlockRepository blockRepository, RoomRepository roomRepository,
                                 RoomTypeRepository roomTypeRepository, BookingRepository bookingRepository,
                                 UserRepository userRepository,
                                 MessageSource messageSource) {
        this.blockRepository = blockRepository;
        this.roomRepository = roomRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.messageSource = messageSource;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public RoomBlock create(RoomBlockForm form) {
        validate(form);
        Room room = roomRepository.findById(form.getRoomId())
            .orElseThrow(() -> new BusinessException(message("admin.room.not-found")));
        roomTypeRepository.findByIdForUpdate(room.getRoomType().getId())
            .orElseThrow(() -> new BusinessException(message("admin.room-type.not-found")));
        room = roomRepository.findByIdForUpdate(form.getRoomId())
            .orElseThrow(() -> new BusinessException(message("admin.room.not-found")));
        List<Booking> affected = bookingRepository.findHeldOverlappingRoomBlock(
            room.getId(), form.getFromDate(), form.getToDate(), HOLDS_ROOM);
        if (!affected.isEmpty()) throw new RoomBlockConflictException(affected,
            message("admin.room-block.booking-conflict"));
        if (blockRepository.existsByRoomIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(
                room.getId(), form.getToDate(), form.getFromDate())) {
            throw new BusinessException(message("admin.room-block.overlap"));
        }
        User actor = currentAdmin();
        return blockRepository.save(new RoomBlock(room, form.getFromDate(), form.getToDate(),
            form.getReason().trim(), actor));
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(Long id) {
        RoomBlock block = blockRepository.findById(id)
            .orElseThrow(() -> new BusinessException(message("admin.room-block.not-found")));
        roomTypeRepository.findByIdForUpdate(block.getRoom().getRoomType().getId())
            .orElseThrow(() -> new BusinessException(message("admin.room-type.not-found")));
        roomRepository.findByIdForUpdate(block.getRoom().getId())
            .orElseThrow(() -> new BusinessException(message("admin.room.not-found")));
        blockRepository.delete(block);
    }

    private void validate(RoomBlockForm form) {
        if (form == null || form.getRoomId() == null || form.getFromDate() == null || form.getToDate() == null
                || form.getReason() == null || form.getReason().isBlank() || form.getReason().length() > 255) {
            throw new BusinessException(message("admin.room-block.invalid"));
        }
        if (form.getFromDate().isAfter(form.getToDate())) {
            throw new BusinessException(message("admin.room-block.date-order"));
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
