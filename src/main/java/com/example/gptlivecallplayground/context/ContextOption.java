package com.example.gptlivecallplayground.context;

/** One entry of an ordered multi-select: id, label and a one-line summary. */
public record ContextOption(Long id, String name, String summary) {
}
