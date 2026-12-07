package com.example.gptlivecallplayground.context;

import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/** A set of frequently asked questions with an optional intro line shown to the agent before them. */
@Entity
@Table(name = "faq_context")
public class FaqContext {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private String intro;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "faq_context_id", nullable = false)
    @OrderBy("position")
    private List<FaqContextItem> items = new ArrayList<>();

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getIntro() { return intro; }
    public void setIntro(String intro) { this.intro = intro; }
    public List<FaqContextItem> getItems() { return items; }
}
