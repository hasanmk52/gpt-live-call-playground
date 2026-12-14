package com.example.gptlivecallplayground.lookup;

/** An input of a lookup: a {@code {name}} placeholder (URL) or a {@code :name} bind (SQL). Context inputs come from the call. */
public record AIAgentLookupInput(String name, boolean context) {
}
