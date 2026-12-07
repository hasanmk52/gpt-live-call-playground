package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.tools.ToolDefinition;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A reusable bundle: ordered System / Customer info / FAQ sections plus the backend tools they come with.
 * An AI agent call picks one or more of these.
 */
@Entity
@Table(name = "call_context")
public class CallContext {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;

    @ManyToMany
    @JoinTable(name = "call_context_system", joinColumns = @JoinColumn(name = "call_context_id"),
            inverseJoinColumns = @JoinColumn(name = "system_context_id"))
    @OrderColumn(name = "position")
    private List<SystemContext> systemContexts = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "call_context_customer_info", joinColumns = @JoinColumn(name = "call_context_id"),
            inverseJoinColumns = @JoinColumn(name = "customer_info_context_id"))
    @OrderColumn(name = "position")
    private List<CustomerInfoContext> customerInfoContexts = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "call_context_faq", joinColumns = @JoinColumn(name = "call_context_id"),
            inverseJoinColumns = @JoinColumn(name = "faq_context_id"))
    @OrderColumn(name = "position")
    private List<FaqContext> faqContexts = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "call_context_tool", joinColumns = @JoinColumn(name = "call_context_id"),
            inverseJoinColumns = @JoinColumn(name = "tool_id"))
    private Set<ToolDefinition> tools = new LinkedHashSet<>();

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<SystemContext> getSystemContexts() { return systemContexts; }
    public List<CustomerInfoContext> getCustomerInfoContexts() { return customerInfoContexts; }
    public List<FaqContext> getFaqContexts() { return faqContexts; }
    public Set<ToolDefinition> getTools() { return tools; }
}
