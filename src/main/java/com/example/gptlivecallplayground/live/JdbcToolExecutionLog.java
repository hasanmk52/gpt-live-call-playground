package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.tools.ToolResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcToolExecutionLog implements ToolExecutionLog {
    private final JdbcClient jdbc;

    public JdbcToolExecutionLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean begin(String sessionId, String callId, String toolName, String argumentsJson) {
        int inserted = jdbc.sql("""
                        INSERT INTO tool_execution (session_id, call_id, tool_name, arguments, status)
                        VALUES (:session, :call, :tool, :args, 'RUNNING')
                        ON CONFLICT (session_id, call_id) DO NOTHING""")
                .param("session", sessionId).param("call", callId).param("tool", toolName)
                .param("args", argumentsJson)
                .update();
        return inserted == 1;
    }

    @Override
    public void finish(String sessionId, String callId, ToolResult result, long durationMs) {
        jdbc.sql("""
                        UPDATE tool_execution SET status = :status, result = :result, error_code = :code, duration_ms = :ms
                        WHERE session_id = :session AND call_id = :call""")
                .param("status", result.ok() ? "OK" : "ERROR").param("result", result.outputJson())
                .param("code", result.errorCode()).param("ms", durationMs)
                .param("session", sessionId).param("call", callId)
                .update();
    }
}
