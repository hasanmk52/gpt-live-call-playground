package com.example.gptlivecallplayground.web;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.NoSuchElementException;

/** Debug / Event history: sessions, their events and tool executions. Live view is in the playground. */
@Controller
public class DebugController {

    public record SessionRow(String id, String agentName, OffsetDateTime startedAt, OffsetDateTime closedAt,
                             String closeReason, Integer usageSeconds, long events, long toolCalls) {
    }

    public record ToolRow(String callId, String tool, String status, String arguments, String result,
                          Long durationMs, String errorCode, Long lookupId, String lookupName) {
    }

    private final JdbcClient jdbc;

    public DebugController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/debug")
    String list(Model model) {
        List<SessionRow> sessions = jdbc.sql("""
                        SELECT s.id, a.name AS agent_name, s.started_at, s.closed_at, s.close_reason, s.usage_seconds,
                               (SELECT count(*) FROM session_event e WHERE e.session_id = s.id) AS events,
                               (SELECT count(*) FROM tool_execution t WHERE t.session_id = s.id) AS tool_calls
                        FROM live_session s LEFT JOIN agent_call a ON a.id = s.agent_call_id
                        ORDER BY s.started_at DESC LIMIT 100""")
                .query((rs, n) -> new SessionRow(rs.getString("id"), rs.getString("agent_name"),
                        rs.getObject("started_at", OffsetDateTime.class), rs.getObject("closed_at", OffsetDateTime.class),
                        rs.getString("close_reason"), (Integer) rs.getObject("usage_seconds"),
                        rs.getLong("events"), rs.getLong("tool_calls")))
                .list();
        model.addAttribute("sessions", sessions);
        model.addAttribute("active", "debug");
        return "debug/list";
    }

    @GetMapping("/debug/{sessionId}")
    String detail(@PathVariable String sessionId, Model model) {
        SessionRow session = jdbc.sql("""
                        SELECT s.id, a.name AS agent_name, s.started_at, s.closed_at, s.close_reason, s.usage_seconds, 0 AS events, 0 AS tool_calls
                        FROM live_session s LEFT JOIN agent_call a ON a.id = s.agent_call_id WHERE s.id = :id""")
                .param("id", sessionId)
                .query((rs, n) -> new SessionRow(rs.getString("id"), rs.getString("agent_name"),
                        rs.getObject("started_at", OffsetDateTime.class), rs.getObject("closed_at", OffsetDateTime.class),
                        rs.getString("close_reason"), (Integer) rs.getObject("usage_seconds"), 0, 0))
                .optional().orElseThrow(() -> new NoSuchElementException("Session not found"));
        List<ToolRow> tools = jdbc.sql("""
                        SELECT t.call_id, t.tool_name, t.status, t.arguments, t.result, t.duration_ms, t.error_code,
                               t.lookup_id, l.name AS lookup_name
                        FROM tool_execution t LEFT JOIN ai_agent_lookup l ON l.id = t.lookup_id
                        WHERE t.session_id = :id ORDER BY t.started_at""")
                .param("id", sessionId)
                .query((rs, n) -> new ToolRow(rs.getString("call_id"), rs.getString("tool_name"), rs.getString("status"),
                        rs.getString("arguments"), rs.getString("result"), (Long) rs.getObject("duration_ms"),
                        rs.getString("error_code"), (Long) rs.getObject("lookup_id"), rs.getString("lookup_name")))
                .list();
        model.addAttribute("session", session);
        model.addAttribute("toolRows", tools);
        model.addAttribute("active", "debug");
        return "debug/detail";
    }
}
