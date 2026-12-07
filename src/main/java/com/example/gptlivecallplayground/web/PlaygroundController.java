package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.live.JdbcEventLog;
import com.example.gptlivecallplayground.live.LiveSessionClient;
import com.example.gptlivecallplayground.live.LiveSessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/** Voice Playground page plus the JSON API the browser uses. The browser never sees the OpenAI API key. */
@Controller
public class PlaygroundController {

    public record StartRequest(@NotNull Long agentCallId, @NotNull Long customerId, @NotBlank String sdp) {
    }

    private final AgentCallService agents;
    private final SampleCustomerRepository customers;
    private final LiveSessionService sessions;
    private final LiveSessionClient client;
    private final JdbcEventLog eventLog;
    private final OpenAiProperties properties;

    public PlaygroundController(AgentCallService agents, SampleCustomerRepository customers, LiveSessionService sessions,
                                LiveSessionClient client, JdbcEventLog eventLog, OpenAiProperties properties) {
        this.agents = agents;
        this.customers = customers;
        this.sessions = sessions;
        this.client = client;
        this.eventLog = eventLog;
        this.properties = properties;
    }

    @GetMapping("/")
    String home() {
        return "redirect:/playground";
    }

    @GetMapping("/playground")
    String playground(@RequestParam(required = false) Long agent, Model model) {
        model.addAttribute("agents", agents.list());
        model.addAttribute("customers", customers.findAll());
        model.addAttribute("selected", agent);
        model.addAttribute("apiKeyConfigured", properties.hasApiKey());
        model.addAttribute("active", "playground");
        return "playground";
    }

    /** Step 3-4 of the flow: browser SDP offer in, SDP answer out. The backend holds the API key. */
    @PostMapping("/api/live/sessions")
    @ResponseBody
    Map<String, String> start(@Valid @RequestBody StartRequest request) {
        LiveSessionService.StartedSession started = sessions.start(request.agentCallId(), request.customerId(), request.sdp());
        return Map.of("sessionId", started.sessionId(), "sdp", started.sdpAnswer());
    }

    @PostMapping("/api/live/sessions/{id}/close")
    @ResponseBody
    Map<String, String> close(@PathVariable String id) {
        sessions.close(id);
        return Map.of("status", "closed");
    }

    @GetMapping(value = "/api/live/sessions/{id}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ResponseBody
    SseEmitter events(@PathVariable String id) {
        return eventLog.subscribe(id);
    }

    @GetMapping("/api/live/sessions/{id}/events.json")
    @ResponseBody
    Object eventsJson(@PathVariable String id) {
        return eventLog.load(id, 0);
    }

    /** "Check models" button: confirms the configured model ids exist for this API key. */
    @GetMapping("/api/openai/models/check")
    @ResponseBody
    List<Map<String, Object>> checkModels(@RequestParam("id") List<String> ids) {
        return ids.stream().distinct().map(id -> {
            int status = client.modelStatus(id);
            return Map.<String, Object>of("id", id, "status", status, "ok", status == 200);
        }).toList();
    }
}
