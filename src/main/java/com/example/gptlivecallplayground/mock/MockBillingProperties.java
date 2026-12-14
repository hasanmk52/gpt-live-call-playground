package com.example.gptlivecallplayground.mock;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param token the Bearer token the mock billing endpoint accepts (demo only) */
@ConfigurationProperties("mock-billing")
public record MockBillingProperties(String token) {
}
