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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/room-blocks")
public class AdminRoomBlockController {
    private final RoomBlockAdminService service;
    private final RoomBlockRepository blockRepository;
    private final RoomRepository roomRepository;
    private final MessageSource messageSource;

    public AdminRoomBlockController(RoomBlockAdminService service, RoomBlockRepository blockRepository,
                                    RoomRepository roomRepository, MessageSource messageSource) {
        this.service = service;
        this.blockRepository = blockRepository;
        this.roomRepository = roomRepository;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("blocks", blockRepository.findAllByOrderByFromDateAscToDateAsc());
        model.addAttribute("rooms", roomRepository.findAllByOrderByRoomTypeNameAscRoomNumberAsc());
        model.addAttribute("form", new RoomBlockForm());
        return "admin/room-blocks";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") RoomBlockForm form, BindingResult result,
                         Model model, RedirectAttributes redirect) {
        if (result.hasErrors()) {
            addListModel(model);
            return "admin/room-blocks";
        }
        try {
            service.create(form);
            redirect.addFlashAttribute("successMessage", message("admin.room-blocks.saved"));
            return "redirect:/admin/room-blocks";
        } catch (RoomBlockConflictException exception) {
            result.reject("admin.room-block.booking-conflict", exception.getMessage());
            model.addAttribute("affectedBookings", exception.getAffectedBookings());
            addListModel(model);
            return "admin/room-blocks";
        } catch (BusinessException exception) {
            result.reject("admin.room-block.error", exception.getMessage());
            addListModel(model);
            return "admin/room-blocks";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        service.delete(id);
        redirect.addFlashAttribute("successMessage", message("admin.room-blocks.deleted"));
        return "redirect:/admin/room-blocks";
    }

    private void addListModel(Model model) {
        model.addAttribute("blocks", blockRepository.findAllByOrderByFromDateAscToDateAsc());
        model.addAttribute("rooms", roomRepository.findAllByOrderByRoomTypeNameAscRoomNumberAsc());
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, LocaleContextHolder.getLocale());
    }
}
