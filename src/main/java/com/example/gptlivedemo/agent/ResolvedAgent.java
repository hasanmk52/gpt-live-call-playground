package com.example.gptlivedemo.agent;

import com.example.gptlivedemo.context.ResolvedCall;

/** An agent's own settings together with everything its call contexts contribute, loaded in one transaction. */
public record ResolvedAgent(AgentCall agent, ResolvedCall call) {
}
