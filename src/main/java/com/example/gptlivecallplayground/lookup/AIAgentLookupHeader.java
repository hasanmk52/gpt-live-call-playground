package com.example.gptlivecallplayground.lookup;

/** A request header of a URL lookup. A secret header's value is write-only: it is never shown, returned or logged. */
public record AIAgentLookupHeader(String name, String value, boolean secret) {

    @Override
    public String toString() {
        return "AIAgentLookupHeader[name=" + name + ", value=" + (value == null ? "null" : "****") + ", secret=" + secret + "]";
    }
}
