package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.tools.ToolResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class JdbcToolExecutionLog implements ToolExecutionLog {
    /** Arguments and results are kept for the debug screen only; cut them so one big answer cannot fill the table. */
    static final int MAX_STORED_CHARS = 2000;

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
                .param("args", cut(argumentsJson))
                .update();
        return inserted == 1;
    }

    @Override
    public void finish(String sessionId, String callId, ToolResult result, long durationMs) {
        jdbc.sql("""
                        UPDATE tool_execution SET status = :status, result = :result, error_code = :code, duration_ms = :ms,
                            lookup_id = :lookup
                        WHERE session_id = :session AND call_id = :call""")
                .param("status", result.ok() ? "OK" : "ERROR").param("result", cut(result.outputJson()))
                .param("lookup", result.lookupId())
                .param("code", result.errorCode()).param("ms", durationMs)
                .param("session", sessionId).param("call", callId)
                .update();
    }

    static String cut(String text) {
        return text == null || text.length() <= MAX_STORED_CHARS ? text : text.substring(0, MAX_STORED_CHARS);
    }
}
