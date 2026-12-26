package com.staybook.staybook.room;

import com.staybook.staybook.audit.AuditService;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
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
public class SeasonPriceAdminService {
    private final SeasonPriceRepository seasonRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final MessageSource messageSource;

    public SeasonPriceAdminService(SeasonPriceRepository seasonRepository, RoomTypeRepository roomTypeRepository,
                                   UserRepository userRepository, AuditService auditService,
                                   MessageSource messageSource) {
        this.seasonRepository = seasonRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.messageSource = messageSource;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public SeasonPrice save(Long id, SeasonPriceForm form) {
        validate(form);
        SeasonPrice season = id == null ? null : seasonRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new BusinessException(message("admin.season.not-found")));

        List<Long> typeIds = new ArrayList<>();
        if (season != null) typeIds.add(season.getRoomType().getId());
        if (!typeIds.contains(form.getRoomTypeId())) typeIds.add(form.getRoomTypeId());
        typeIds.sort(Comparator.naturalOrder());
        Map<Long, RoomType> lockedTypes = new LinkedHashMap<>();
        for (Long typeId : typeIds) {
            RoomType lockedType = roomTypeRepository.findByIdForUpdate(typeId)
                .orElseThrow(() -> new BusinessException(message("admin.room-type.not-found")));
            lockedTypes.put(typeId, lockedType);
        }
        RoomType roomType = lockedTypes.get(form.getRoomTypeId());
        List<SeasonPrice> conflicts = seasonRepository.findOverlapping(
            roomType.getId(), form.getFromDate(), form.getToDate(), id);
        if (!conflicts.isEmpty()) {
            throw new BusinessException(message("admin.season.overlap"));
        }

        User actor = currentAdmin();
        long oldPrice = season == null ? 0 : season.getBasePrice();
        if (season == null) {
            season = new SeasonPrice(roomType, form.getName().trim(), form.getFromDate(),
                form.getToDate(), form.getBasePrice());
        } else {
            season.update(roomType, form.getName().trim(), form.getFromDate(),
                form.getToDate(), form.getBasePrice());
        }
        SeasonPrice saved = seasonRepository.save(season);
        String change = message(id == null ? "admin.audit.season.created" : "admin.audit.season.updated",
            saved.getName(), oldPrice, saved.getBasePrice(), saved.getFromDate(), saved.getToDate());
        auditService.record(actor, id == null ? "SEASON_PRICE_CREATED" : "SEASON_PRICE_UPDATED",
            "SEASON_PRICE", saved.getId(), change);
        return saved;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(Long id) {
        SeasonPrice season = seasonRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new BusinessException(message("admin.season.not-found")));
        User actor = currentAdmin();
        auditService.record(actor, "SEASON_PRICE_DELETED", "SEASON_PRICE", season.getId(),
            message("admin.audit.season.deleted", season.getName(), season.getBasePrice()));
        seasonRepository.delete(season);
    }

    private void validate(SeasonPriceForm form) {
        if (form == null || form.getRoomTypeId() == null || form.getName() == null || form.getName().isBlank()
                || form.getName().length() > 100 || form.getFromDate() == null || form.getToDate() == null
                || form.getBasePrice() <= 0) {
            throw new BusinessException(message("admin.season.invalid"));
        }
        if (form.getFromDate().isAfter(form.getToDate())) {
            throw new BusinessException(message("admin.season.date-order"));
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
