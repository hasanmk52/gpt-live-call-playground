package com.example.gptlivecallplayground.tools;

/** A tool that breaks a save rule; {@link #field()} is the form field the message belongs to. */
public class ToolFieldException extends RuntimeException {
    private final String field;

    public ToolFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
