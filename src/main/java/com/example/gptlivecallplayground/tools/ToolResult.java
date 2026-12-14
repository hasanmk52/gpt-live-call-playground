package com.example.gptlivecallplayground.tools;

/**
 * Outcome of one tool call. {@code outputJson} is exactly what is sent to GPT-Live as {@code function_call_output.output}:
 * {@code {"ok":true,"found":...,"result":{...}}} or {@code {"ok":false,"error":{"code":"...","message":"..."}}}.
 * {@code lookupId} is the lookup that ran, if any (kept in the tool execution log).
 */
public record ToolResult(boolean ok, String outputJson, String errorCode, Long lookupId) {

    public ToolResult(boolean ok, String outputJson, String errorCode) {
        this(ok, outputJson, errorCode, null);
    }
}
