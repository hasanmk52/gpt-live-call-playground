package com.example.gptlivecallplayground.context;

import jakarta.persistence.*;

@Entity
@Table(name = "faq_context_item")
public class FaqContextItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private int position;
    private String question;
    private String answer;

    protected FaqContextItem() {
    }

    public FaqContextItem(int position, String question, String answer) {
        this.position = position;
        this.question = question;
        this.answer = answer;
    }

    public Long getId() { return id; }
    public int getPosition() { return position; }
    public String getQuestion() { return question; }
    public String getAnswer() { return answer; }
}
