package com.staybook.staybook.review;

import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/reviews")
public class AdminReviewController {
    private final ReviewService reviewService;
    private final UserRepository userRepository;
    private final MessageSource messageSource;

    public AdminReviewController(ReviewService reviewService, UserRepository userRepository,
                                 MessageSource messageSource) {
        this.reviewService = reviewService;
        this.userRepository = userRepository;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String reviews(Authentication authentication, Model model) {
        model.addAttribute("reviews", reviewService.allForAdmin(currentAdmin(authentication)));
        return "admin/reviews";
    }

    @PostMapping("/{id}/visibility")
    public String setVisibility(@PathVariable Long id, @RequestParam boolean hidden,
                                Authentication authentication, RedirectAttributes redirect) {
        reviewService.setHidden(id, hidden, currentAdmin(authentication));
        String key = hidden ? "admin.reviews.hidden-success" : "admin.reviews.shown-success";
        redirect.addFlashAttribute("successMessage",
            messageSource.getMessage(key, null, LocaleContextHolder.getLocale()));
        return "redirect:/admin/reviews";
    }

    private User currentAdmin(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
            .orElseThrow(() -> new AccessDeniedException(
                messageSource.getMessage("admin.reports.access-denied", null, LocaleContextHolder.getLocale())));
    }
}
