package com.example.gptlivecallplayground.context;

import jakarta.persistence.*;

/** What the agent knows about the person on the call: a template whose {{variables}} are filled for the chosen customer. */
@Entity
@Table(name = "customer_info_context")
public class CustomerInfoContext {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private String template;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTemplate() { return template; }
    public void setTemplate(String template) { this.template = template; }
}
