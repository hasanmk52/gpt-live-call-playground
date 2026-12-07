package com.example.gptlivecallplayground.tools;

/** LOOKUP tools only read data (safe to retry); ACTION tools change data and must never run twice for one call. */
public enum ToolType {
    LOOKUP("Looks something up"),
    ACTION("Saves something");

    private final String label;

    ToolType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
