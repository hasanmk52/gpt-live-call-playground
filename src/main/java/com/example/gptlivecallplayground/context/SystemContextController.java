package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.agent.PromptAssembler;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "System Context" screens: general instructions shared by many call contexts. */
@Controller
public class SystemContextController {
    private final SystemContextService service;

    public SystemContextController(SystemContextService service) {
        this.service = service;
    }

    @GetMapping("/system-contexts")
    String list(Model model) {
        model.addAttribute("rows", service.rows());
        model.addAttribute("listTitle", "System contexts");
        model.addAttribute("crumb", "System Context");
        model.addAttribute("lead", "General instructions that apply to every call that uses the section: tone, greeting and how to end the call.");
        model.addAttribute("basePath", "/system-contexts");
        model.addAttribute("newLabel", "New system context");
        model.addAttribute("detailLabel", "Instructions");
        model.addAttribute("active", "system");
        return "contexts/list";
    }

    @GetMapping("/system-contexts/new")
    String create(Model model) {
        return form(model, new SystemContextForm(), null);
    }

    @GetMapping("/system-contexts/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/system-contexts")
    String save(@Valid @ModelAttribute("form") SystemContextForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return form(model, form, form.getId());
        }
        redirect.addFlashAttribute("flash", "Saved \"" + service.save(form).getName() + "\"");
        return "redirect:/system-contexts";
    }

    @PostMapping("/system-contexts/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "System context deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/system-contexts";
    }

    private String form(Model model, SystemContextForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("usedIn", id == null ? java.util.List.of() : service.usedIn(id));
        model.addAttribute("variables", PromptAssembler.VARIABLES);
        model.addAttribute("active", "system");
        return "contexts/system-form";
    }
}
