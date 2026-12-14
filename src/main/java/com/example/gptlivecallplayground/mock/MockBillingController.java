package com.example.gptlivecallplayground.mock;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * DEMO ONLY: a stand-in for a customer's billing API, served by the playground itself so the "Account balance (billing
 * API)" lookup has something to call. It needs {@code Authorization: Bearer <mock-billing.token>} and only answers for
 * the customer who owns the account: a made-up account number of another customer is a 404 (which is why
 * {@code customerId} is a context input filled from the call, not something the model supplies).
 *
 * <p>The body is deliberately large so that picking three fields out of it with JsonPath is visible. {@code delay}
 * (milliseconds, default 150, at most 10000) makes the answer slow, for the timeout demo.
 */
@RestController
public class MockBillingController {
    private static final long DEFAULT_DELAY_MS = 150;
    private static final long MAX_DELAY_MS = 10_000;

    private final MockBillingProperties properties;
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    public MockBillingController(MockBillingProperties properties, JdbcClient jdbc, JsonMapper mapper) {
        this.properties = properties;
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @GetMapping(value = "/mock/billing/accounts/{accountNumber}/balance", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> balance(@PathVariable String accountNumber,
                                   @RequestParam(required = false) String customer,
                                   @RequestParam(defaultValue = "" + DEFAULT_DELAY_MS) long delay,
                                   @RequestHeader(value = "Authorization", required = false) String authorization)
            throws InterruptedException {
        if (!bearerMatches(authorization)) {
            return ResponseEntity.status(401).body("{\"error\":\"unauthorized\"}");
        }
        Optional<Map<String, Object>> account = jdbc.sql("""
                        SELECT a.account_no, a.customer_id, a.balance, a.currency, a.due_date,
                               c.name AS customer_name,
                               p.last_payment, p.last_payment_date
                        FROM demo_account a
                        LEFT JOIN sample_customer c ON c.id::text = a.customer_id
                        LEFT JOIN account p ON p.account_number = a.account_no
                        WHERE lower(a.account_no) = lower(:account)""")
                .param("account", accountNumber).query().listOfRows().stream().findFirst();
        if (account.isEmpty() || customer == null || !customer.equals(account.get().get("customer_id"))) {
            return ResponseEntity.status(404).body("{\"error\":\"not_found\"}");
        }

        Thread.sleep(Math.min(Math.max(delay, 0), MAX_DELAY_MS));
        return ResponseEntity.ok(mapper.writeValueAsString(body(account.get())));
    }

    private ObjectNode body(Map<String, Object> row) {
        BigDecimal balance = (BigDecimal) row.get("balance");
        LocalDate due = row.get("due_date") == null ? null : ((java.sql.Date) row.get("due_date")).toLocalDate();
        String name = (String) row.get("customer_name");

        ObjectNode root = mapper.createObjectNode();
        ObjectNode data = root.putObject("data");

        ObjectNode who = data.putObject("customer");
        who.put("id", (String) row.get("customer_id"));
        who.put("name", name == null ? "Customer" : name);
        who.put("email", (name == null ? "customer" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", ".")) + "@example.com");
        who.put("segment", "residential");
        ObjectNode address = who.putObject("address");
        address.put("line1", "12 Oak St");
        address.put("city", "Springfield");
        address.put("country", "US");

        ObjectNode account = data.putObject("account");
        account.put("number", (String) row.get("account_no"));
        account.put("status", "active");
        account.put("openedOn", "2021-03-14");

        ObjectNode money = data.putObject("balance");
        money.put("amount", balance);
        money.put("currency", (String) row.get("currency"));
        money.put("overdue", due != null && balance.signum() > 0 && due.isBefore(LocalDate.now()));
        if (due != null) {
            data.put("nextDueDate", due.toString());
        }

        BigDecimal lastAmount = (BigDecimal) row.get("last_payment");
        if (lastAmount != null && row.get("last_payment_date") != null) {
            String lastDate = ((java.sql.Date) row.get("last_payment_date")).toLocalDate().toString();
            ObjectNode last = data.putObject("lastPayment");
            last.put("amount", lastAmount);
            last.put("date", lastDate);
            last.put("method", "card");
            ArrayNode history = data.putArray("history");
            ObjectNode payment = history.addObject();
            payment.put("date", lastDate);
            payment.put("type", "payment");
            payment.put("amount", lastAmount.negate());
            ObjectNode invoice = history.addObject();
            invoice.put("date", LocalDate.parse(lastDate).minusDays(18).toString());
            invoice.put("type", "invoice");
            invoice.put("amount", lastAmount);
        }

        ObjectNode meta = root.putObject("meta");
        meta.put("requestId", UUID.randomUUID().toString());
        meta.put("generatedAt", Instant.now().toString());
        return root;
    }

    private boolean bearerMatches(String authorization) {
        if (authorization == null || properties.token() == null) {
            return false;
        }
        byte[] expected = ("Bearer " + properties.token()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8));
    }
}
