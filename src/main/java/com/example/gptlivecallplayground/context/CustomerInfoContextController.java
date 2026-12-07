package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.agent.PromptAssembler;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

/** "Customer Info Context" screens: a template with {{variables}} previewed for a sample customer. */
@Controller
public class CustomerInfoContextController {
    private final CustomerInfoContextService service;
    private final SampleCustomerRepository customers;
    private final PromptAssembler prompts;

    public CustomerInfoContextController(CustomerInfoContextService service, SampleCustomerRepository customers,
                                         PromptAssembler prompts) {
        this.service = service;
        this.customers = customers;
        this.prompts = prompts;
    }

    @GetMapping("/customer-info-contexts")
    String list(Model model) {
        model.addAttribute("rows", service.rows());
        model.addAttribute("listTitle", "Customer info contexts");
        model.addAttribute("crumb", "Customer Info Context");
        model.addAttribute("lead", "What the agent knows about the person on the call. Variables are filled in for each customer.");
        model.addAttribute("basePath", "/customer-info-contexts");
        model.addAttribute("newLabel", "New customer info context");
        model.addAttribute("detailLabel", "Template");
        model.addAttribute("active", "customerinfo");
        return "contexts/list";
    }

    @GetMapping("/customer-info-contexts/new")
    String create(Model model) {
        CustomerInfoContextForm form = new CustomerInfoContextForm();
        form.setTemplate("Customer name: {{name}}\nPackage: {{package}}\nAccount number: {{account_number}}");
        return form(model, form, null);
    }

    @GetMapping("/customer-info-contexts/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/customer-info-contexts")
    String save(@Valid @ModelAttribute("form") CustomerInfoContextForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return form(model, form, form.getId());
        }
        redirect.addFlashAttribute("flash", "Saved \"" + service.save(form).getName() + "\"");
        return "redirect:/customer-info-contexts";
    }

    @PostMapping("/customer-info-contexts/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "Customer info context deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/customer-info-contexts";
    }

    /** Right-hand preview: how the template reads for the chosen sample customer. */
    @PostMapping("/api/customer-info/preview")
    @ResponseBody
    Map<String, String> preview(@RequestParam(defaultValue = "") String template, @RequestParam(required = false) Long customerId) {
        var customer = customerId == null ? null : customers.findById(customerId).orElse(null);
        return Map.of("text", prompts.fill(template, customer));
    }

    private String form(Model model, CustomerInfoContextForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("usedIn", id == null ? java.util.List.of() : service.usedIn(id));
        model.addAttribute("variables", PromptAssembler.VARIABLES);
        model.addAttribute("customers", customers.findAll());
        model.addAttribute("active", "customerinfo");
        return "contexts/customer-info-form";
    }
}
