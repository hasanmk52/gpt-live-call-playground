package com.example.gptlivecallplayground.context;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

public class FaqContextForm {
    private Long id;
    @NotBlank(message = "Name is required")
    @Size(max = 120)
    private String name;
    private String description = "";
    private String intro = "";
    @Valid
    private List<Faq> items = new ArrayList<>();

    public static class Faq {
        private String question = "";
        private String answer = "";

        public Faq() {
        }

        public Faq(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }

        public String getQuestion() { return question; }
        public void setQuestion(String question) { this.question = question; }
        public String getAnswer() { return answer; }
        public void setAnswer(String answer) { this.answer = answer; }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getIntro() { return intro; }
    public void setIntro(String intro) { this.intro = intro; }
    public List<Faq> getItems() { return items; }
    public void setItems(List<Faq> items) { this.items = items; }
}
