package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.tools.ToolResult;

/** Persistent record of tool executions; its unique (session, call_id) key is the durable deduplication guard. */
public interface ToolExecutionLog {

    /** @return true if this call_id is new for the session, false if it was already recorded (duplicate) */
    boolean begin(String sessionId, String callId, String toolName, String argumentsJson);

    void finish(String sessionId, String callId, ToolResult result, long durationMs);
}
