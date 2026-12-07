package com.example.gptlivecallplayground.tools;

/** A business-level tool failure (bad input, record not found). Its code and message are returned to the model. */
public class ToolException extends RuntimeException {
    private final String code;

    public ToolException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
