package com.example.gptlivecallplayground.lookup;

import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** The "AI Agent Lookups" screens. */
@Controller
public class AIAgentLookupController {
    private final AIAgentLookupService service;
    private final AIAgentLookupProperties properties;
    private final SampleCustomerRepository customers;

    public AIAgentLookupController(AIAgentLookupService service, AIAgentLookupProperties properties,
                                   SampleCustomerRepository customers) {
        this.service = service;
        this.properties = properties;
        this.customers = customers;
    }

    @GetMapping("/lookups")
    String list(Model model) {
        model.addAttribute("rows", service.rows());
        model.addAttribute("active", "lookups");
        return "lookups/list";
    }

    @GetMapping("/lookups/new")
    String create(Model model) {
        return form(model, service.newForm(), null);
    }

    @GetMapping("/lookups/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/lookups")
    String save(@ModelAttribute("form") AIAgentLookupForm form, BindingResult result, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                service.save(form);
                redirect.addFlashAttribute("flash", "Saved \"" + form.getName().strip() + "\"");
                return "redirect:/lookups";
            } catch (AIAgentLookupInvalidException e) {
                for (AIAgentLookupValidator.Violation violation : e.violations()) {
                    result.rejectValue(violation.field(), "lookup.invalid", violation.message());
                }
            }
        }
        service.sanitizeForRedisplay(form);
        return form(model, form, form.getId());
    }

    @PostMapping("/lookups/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "Lookup deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/lookups";
    }

    private String form(Model model, AIAgentLookupForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("existing", id != null);
        model.addAttribute("usedIn", id == null ? List.of() : service.usedIn(id));
        model.addAttribute("inputs", id == null ? List.of() : service.inputs(service.get(id)));
        model.addAttribute("dataSources", properties.sqlDataSources());
        model.addAttribute("customers", customers.findAll());
        model.addAttribute("active", "lookups");
        return "lookups/form";
    }
}
