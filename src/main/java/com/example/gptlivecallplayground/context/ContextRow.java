package com.example.gptlivecallplayground.context;

import java.util.List;

/** One row of a context list screen. */
public record ContextRow(Long id, String name, String description, String detail, List<String> usedIn) {
}
