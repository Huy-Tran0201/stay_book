package com.staybook.staybook.room;

import com.staybook.staybook.common.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/seasons")
public class AdminSeasonController {
    private final SeasonPriceAdminService service;
    private final SeasonPriceRepository seasonRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final MessageSource messageSource;

    public AdminSeasonController(SeasonPriceAdminService service, SeasonPriceRepository seasonRepository,
                                 RoomTypeRepository roomTypeRepository, MessageSource messageSource) {
        this.service = service;
        this.seasonRepository = seasonRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("seasons", seasonRepository.findAllByOrderByRoomTypeNameAscFromDateAsc());
        return "admin/seasons";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        addFormModel(model, new SeasonPriceForm(), null);
        return "admin/season-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        SeasonPrice season = seasonRepository.findById(id)
            .orElseThrow(() -> new BusinessException("Không tìm thấy mùa giá."));
        addFormModel(model, SeasonPriceForm.from(season), id);
        return "admin/season-form";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @Valid @ModelAttribute("form") SeasonPriceForm form,
                       BindingResult result, Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            addFormModel(model, form, id);
            return "admin/season-form";
        }
        try {
            service.save(id, form);
            redirect.addFlashAttribute("successMessage", message("admin.seasons.saved"));
            return "redirect:/admin/seasons";
        } catch (BusinessException exception) {
            result.reject("admin.season.error", exception.getMessage());
            addFormModel(model, form, id);
            return "admin/season-form";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        service.delete(id);
        redirect.addFlashAttribute("successMessage", message("admin.seasons.deleted"));
        return "redirect:/admin/seasons";
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }

    private void addFormModel(Model model, SeasonPriceForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("id", id);
        model.addAttribute("roomTypes", roomTypeRepository.findAll());
    }
}
