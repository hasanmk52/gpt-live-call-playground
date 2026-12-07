package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.context.ResolvedCall;

/** An agent's own settings together with everything its call contexts contribute, loaded in one transaction. */
public record ResolvedAgent(AgentCall agent, ResolvedCall call) {
}
