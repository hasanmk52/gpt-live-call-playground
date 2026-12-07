package com.example.gptlivecallplayground.context;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/** The id lists are in the order the user picked the entries. */
public class CallContextForm {
    private Long id;
    @NotBlank(message = "Name is required")
    @Size(max = 120)
    private String name;
    private String description = "";
    private List<Long> systemIds = new ArrayList<>();
    private List<Long> customerInfoIds = new ArrayList<>();
    private List<Long> faqIds = new ArrayList<>();
    private List<Long> toolIds = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<Long> getSystemIds() { return systemIds; }
    public void setSystemIds(List<Long> systemIds) { this.systemIds = systemIds; }
    public List<Long> getCustomerInfoIds() { return customerInfoIds; }
    public void setCustomerInfoIds(List<Long> customerInfoIds) { this.customerInfoIds = customerInfoIds; }
    public List<Long> getFaqIds() { return faqIds; }
    public void setFaqIds(List<Long> faqIds) { this.faqIds = faqIds; }
    public List<Long> getToolIds() { return toolIds; }
    public void setToolIds(List<Long> toolIds) { this.toolIds = toolIds; }
}
