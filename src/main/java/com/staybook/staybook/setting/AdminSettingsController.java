package com.staybook.staybook.setting;

import com.staybook.staybook.common.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/settings")
public class AdminSettingsController {
    private final SettingAdminService service;
    private final MessageSource messageSource;

    public AdminSettingsController(SettingAdminService service, MessageSource messageSource) {
        this.service = service;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String settings(Model model) {
        model.addAttribute("form", service.load());
        return "admin/settings";
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") SettingForm form, BindingResult result,
                       Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) return "admin/settings";
        try {
            service.save(form);
            redirect.addFlashAttribute("successMessage",
                messageSource.getMessage("admin.settings.saved", null, LocaleContextHolder.getLocale()));
            return "redirect:/admin/settings";
        } catch (BusinessException exception) {
            result.reject("admin.settings.error", exception.getMessage());
            return "admin/settings";
        }
    }
}
