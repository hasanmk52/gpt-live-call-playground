package com.example.gptlivecallplayground.context;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class SystemContextForm {
    private Long id;
    @NotBlank(message = "Name is required")
    @Size(max = 120)
    private String name;
    private String description = "";
    @NotBlank(message = "Instructions are required")
    private String instructions;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
}
