package com.staybook.staybook.review;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.common.exception.ResourceNotFoundException;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final AuditService auditService;
    private final Clock clock;
    private final MessageSource messageSource;

    public ReviewService(BookingRepository bookingRepository, ReviewRepository reviewRepository,
                        AuditService auditService, Clock clock, MessageSource messageSource) {
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
        this.auditService = auditService;
        this.clock = clock;
        this.messageSource = messageSource;
    }

    @Transactional
    public Review submit(String code, User user, ReviewForm form) {
        Booking booking = bookingRepository.findByCodeForUpdate(code)
            .orElseThrow(() -> new ResourceNotFoundException(message("review.booking.not-found")));
        if (booking.getUser() == null || user == null
                || !Objects.equals(booking.getUser().getId(), user.getId())) {
            throw new ResourceNotFoundException(message("review.booking.not-found"));
        }
        if (form == null || form.getStars() == null || form.getStars() < 1 || form.getStars() > 5
                || (form.getComment() != null && form.getComment().length() > 1000)) {
            throw new BusinessException(message("review.invalid"));
        }
        if (booking.getStatus() != BookingStatus.CHECKED_OUT) {
            throw new BusinessException(message("review.after-checkout"));
        }
        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new BusinessException(message("review.already-submitted"));
        }
        String comment = form.getComment() == null ? null : form.getComment().trim();
        return reviewRepository.save(new Review(booking, user, booking.getRoomType(),
            form.getStars(), comment, LocalDateTime.now(clock)));
    }

    @Transactional(readOnly = true)
    public Review findForBooking(Long bookingId) {
        return reviewRepository.findByBookingId(bookingId).orElse(null);
    }

    @Transactional(readOnly = true)
    public List<Review> visibleForRoomType(Long roomTypeId) {
        return reviewRepository.findByRoomTypeIdAndHiddenFalseOrderByCreatedAtDesc(roomTypeId);
    }

    @Transactional(readOnly = true)
    public Double averageVisibleStars(Long roomTypeId) {
        return reviewRepository.averageVisibleStars(roomTypeId);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<Review> allForAdmin(User actor) {
        requireAdmin(actor);
        return reviewRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void setHidden(Long reviewId, boolean hidden, User actor) {
        requireAdmin(actor);
        Review review = reviewRepository.findById(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException(message("review.not-found")));
        review.setHidden(hidden);
        auditService.record(actor, hidden ? "REVIEW_HIDDEN" : "REVIEW_SHOWN",
            "REVIEW", reviewId, hidden ? "Ẩn nhận xét" : "Hiện nhận xét");
    }

    private void requireAdmin(User actor) {
        if (actor == null || actor.getRole() != Role.ADMIN) {
            throw new BusinessException(message("review.admin-only"));
        }
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
