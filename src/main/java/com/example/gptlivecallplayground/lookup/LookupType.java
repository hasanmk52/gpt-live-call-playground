package com.example.gptlivecallplayground.lookup;

/** How a lookup gets its answer. */
public enum LookupType {
    URL_GET("API URL"),
    SQL("SQL");

    private final String label;

    LookupType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
