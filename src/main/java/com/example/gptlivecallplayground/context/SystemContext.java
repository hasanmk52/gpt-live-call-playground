package com.example.gptlivecallplayground.context;

import jakarta.persistence.*;

/** General instructions for the agent (tone, greeting, how to end the call). May use {{dynamic variables}}. */
@Entity
@Table(name = "system_context")
public class SystemContext {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private String instructions;

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
}
