package com.example.gptlivecallplayground.live;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/** Persists session events to PostgreSQL and pushes them to the Debug panel (Server-Sent Events). */
@Component
public class JdbcEventLog implements EventLog {
    private static final Logger log = LoggerFactory.getLogger(JdbcEventLog.class);
    private static final int MAX_SUMMARY = 2000;

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();
    private final Map<String, List<Subscriber>> subscribers = new ConcurrentHashMap<>();

    private static final class Subscriber {
        final SseEmitter emitter = new SseEmitter(0L); // no timeout; closed when the browser disconnects
        long lastSeq = -1;
    }

    public JdbcEventLog(JdbcClient jdbc, JsonMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public void log(String sessionId, String direction, String category, String type, String delegationId,
                    String summary, JsonNode payload) {
        long seq = sequences.computeIfAbsent(sessionId, id -> new AtomicLong(nextSeqFromDb(id))).incrementAndGet();
        String shortSummary = summary == null ? null
                : (summary.length() > MAX_SUMMARY ? summary.substring(0, MAX_SUMMARY) + "…" : summary);
        try {
            jdbc.sql("""
                            INSERT INTO session_event (session_id, seq, direction, category, event_type, delegation_id, summary, payload)
                            VALUES (:session, :seq, :direction, :category, :type, :delegation, :summary, CAST(:payload AS jsonb))""")
                    .param("session", sessionId).param("seq", seq).param("direction", direction)
                    .param("category", category).param("type", type).param("delegation", delegationId)
                    .param("summary", shortSummary)
                    .param("payload", payload == null ? null : mapper.writeValueAsString(payload))
                    .update();
        } catch (RuntimeException e) {
            log.warn("Could not persist event {} for session {}: {}", type, sessionId, e.getMessage());
        }
        publish(sessionId, new EventRecord(seq, Instant.now().toString(), direction, category, type, delegationId,
                shortSummary, payload));
    }

    private long nextSeqFromDb(String sessionId) {
        Long max = jdbc.sql("SELECT COALESCE(MAX(seq), 0) FROM session_event WHERE session_id = :s")
                .param("s", sessionId).query(Long.class).single();
        return max == null ? 0 : max;
    }

    public List<EventRecord> load(String sessionId, long afterSeq) {
        return jdbc.sql("""
                        SELECT seq, occurred_at, direction, category, event_type, delegation_id, summary, payload::text AS payload
                        FROM session_event WHERE session_id = :s AND seq > :after ORDER BY seq""")
                .param("s", sessionId).param("after", afterSeq)
                .query((rs, row) -> new EventRecord(rs.getLong("seq"), rs.getTimestamp("occurred_at").toInstant().toString(),
                        rs.getString("direction"), rs.getString("category"), rs.getString("event_type"),
                        rs.getString("delegation_id"), rs.getString("summary"),
                        rs.getString("payload") == null ? null : mapper.readTree(rs.getString("payload"))))
                .list();
    }

    /** Streams the stored backlog followed by live events. */
    public SseEmitter subscribe(String sessionId) {
        Subscriber subscriber = new Subscriber();
        SseEmitter emitter = subscriber.emitter;
        List<Subscriber> list = subscribers.computeIfAbsent(sessionId, id -> new CopyOnWriteArrayList<>());
        Runnable remove = () -> list.remove(subscriber);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());

        for (EventRecord record : load(sessionId, 0)) {
            deliver(subscriber, record);
        }
        list.add(subscriber);
        for (EventRecord record : load(sessionId, subscriber.lastSeq)) { // close the gap while registering
            deliver(subscriber, record);
        }
        return emitter;
    }

    private void publish(String sessionId, EventRecord record) {
        List<Subscriber> list = subscribers.get(sessionId);
        if (list != null) {
            list.forEach(subscriber -> deliver(subscriber, record));
        }
    }

    private void deliver(Subscriber subscriber, EventRecord record) {
        synchronized (subscriber) {
            if (record.seq() <= subscriber.lastSeq) {
                return;
            }
            try {
                subscriber.emitter.send(SseEmitter.event().name("log").data(mapper.writeValueAsString(record)));
                subscriber.lastSeq = record.seq();
            } catch (IOException | IllegalStateException e) {
                subscriber.emitter.completeWithError(e);
            }
        }
    }
}
