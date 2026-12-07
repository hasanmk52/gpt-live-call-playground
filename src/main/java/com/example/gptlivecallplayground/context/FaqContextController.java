package com.example.gptlivecallplayground.context;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "FAQ Context" screens: an intro line plus question/answer pairs. */
@Controller
public class FaqContextController {
    private final FaqContextService service;

    public FaqContextController(FaqContextService service) {
        this.service = service;
    }

    @GetMapping("/faq-contexts")
    String list(Model model) {
        model.addAttribute("rows", service.rows());
        model.addAttribute("listTitle", "FAQ contexts");
        model.addAttribute("crumb", "FAQ Context");
        model.addAttribute("lead", "Frequently asked questions the agent can answer on the call.");
        model.addAttribute("basePath", "/faq-contexts");
        model.addAttribute("newLabel", "New FAQ context");
        model.addAttribute("detailLabel", "Questions");
        model.addAttribute("active", "faq");
        return "contexts/list";
    }

    @GetMapping("/faq-contexts/new")
    String create(Model model) {
        FaqContextForm form = new FaqContextForm();
        form.getItems().add(new FaqContextForm.Faq());
        return form(model, form, null);
    }

    @GetMapping("/faq-contexts/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/faq-contexts")
    String save(@Valid @ModelAttribute("form") FaqContextForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        form.getItems().forEach(faq -> {
            if (faq.getQuestion() == null) faq.setQuestion("");
            if (faq.getAnswer() == null) faq.setAnswer("");
        });
        boolean any = false;
        for (int i = 0; i < form.getItems().size(); i++) {
            FaqContextForm.Faq faq = form.getItems().get(i);
            boolean q = !faq.getQuestion().isBlank(), a = !faq.getAnswer().isBlank();
            any |= q && a;
            if (q != a) {
                result.rejectValue("items[" + i + "]." + (q ? "answer" : "question"), "faq.incomplete",
                        "Each FAQ needs both a question and an answer");
            }
        }
        if (!any && !result.hasFieldErrors("items")) {
            result.rejectValue("items", "faq.empty", "Add at least one question with an answer");
        }
        if (result.hasErrors()) {
            return form(model, form, form.getId());
        }
        redirect.addFlashAttribute("flash", "Saved \"" + service.save(form).getName() + "\"");
        return "redirect:/faq-contexts";
    }

    @PostMapping("/faq-contexts/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "FAQ context deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/faq-contexts";
    }

    private String form(Model model, FaqContextForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("usedIn", id == null ? java.util.List.of() : service.usedIn(id));
        model.addAttribute("active", "faq");
        return "contexts/faq-form";
    }
}
