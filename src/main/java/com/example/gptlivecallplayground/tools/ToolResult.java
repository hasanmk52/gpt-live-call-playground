package com.example.gptlivecallplayground.tools;

/**
 * Outcome of one tool call. {@code outputJson} is exactly what is sent to GPT-Live as {@code function_call_output.output}:
 * {@code {"ok":true,"result":...}} or {@code {"ok":false,"error":{"code":"...","message":"..."}}}.
 */
public record ToolResult(boolean ok, String outputJson, String errorCode) {
}
