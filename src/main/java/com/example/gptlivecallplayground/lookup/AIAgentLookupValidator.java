package com.example.gptlivecallplayground.lookup;

import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The save rules of a lookup, copied from production's validator. Returns every problem with the form field it belongs
 * to ({@code name}, {@code urlTemplate}, {@code outputs[1].name}, ...) so the screen can show it next to the field.
 */
@Component
public class AIAgentLookupValidator {

    public record Violation(String field, String message) {
    }

    private static final Pattern SELECT_START = Pattern.compile("^(select|with)\\b.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SQL_OBFUSCATION = Pattern.compile("--|/\\*|\\$|\\\\");
    private static final Pattern SQL_LITERAL = Pattern.compile("'(?:[^']|'')*'");
    private static final Pattern SQL_WRITE = Pattern.compile("\\b(insert|update|delete|merge|into|truncate|drop|alter|create|grant|revoke|copy|call|do|set|lock"
            + "|for\\s+(update|share|no\\s+key|key\\s+share))\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQL_FUNCTION = Pattern.compile("\\b(pg_sleep\\w*|pg_read_\\w+|pg_ls_\\w+|pg_stat_file|nextval|setval|lo_\\w+|dblink\\w*|set_config"
            + "|current_setting|pg_terminate_backend|pg_cancel_backend|pg_advisory\\w*)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQL_CONFIG_TABLE = Pattern.compile("\\b(ai_agent_lookup|request_headers)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern OUTPUT_NAME = Pattern.compile("[a-z][a-z0-9_]{0,59}");
    private static final Pattern HEADER_NAME = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[^{}]*}");

    public static final int URL_MAX_LENGTH = 2000;
    public static final int TIMEOUT_MIN = 100;
    public static final int TIMEOUT_MAX = 8000;

    private final AIAgentLookupProperties properties;

    public AIAgentLookupValidator(AIAgentLookupProperties properties) {
        this.properties = properties;
    }

    public List<Violation> validate(AIAgentLookupDefinition lookup) {
        List<Violation> problems = new ArrayList<>();

        if (isBlank(lookup.name())) {
            problems.add(new Violation("name", "Name is required"));
        }
        if (lookup.type() == null) {
            problems.add(new Violation("type", "Type is required"));
        }
        if (lookup.timeoutMs() == null || lookup.timeoutMs() < TIMEOUT_MIN || lookup.timeoutMs() > TIMEOUT_MAX) {
            problems.add(new Violation("timeoutMs", "Timeout must be between " + TIMEOUT_MIN + " and " + TIMEOUT_MAX + " ms"));
        }
        validateOutputs(lookup, problems);

        if (lookup.type() == LookupType.SQL) {
            validateSql(lookup, problems);
        } else if (lookup.type() == LookupType.URL_GET) {
            validateUrl(lookup, problems);
        }
        validateInputNames(lookup, problems);
        return problems;
    }

    private void validateOutputs(AIAgentLookupDefinition lookup, List<Violation> problems) {
        if (lookup.outputs().isEmpty()) {
            problems.add(new Violation("outputs", "Add at least one output"));
            return;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < lookup.outputs().size(); i++) {
            AIAgentLookupOutput output = lookup.outputs().get(i);
            String name = output.name();
            if (isBlank(name) || !OUTPUT_NAME.matcher(name).matches()) {
                problems.add(new Violation("outputs[" + i + "].name",
                        "Output names are lowercase letters, digits and underscores, starting with a letter (up to 60)"));
            } else if (!seen.add(name)) {
                problems.add(new Violation("outputs[" + i + "].name", "Output name '" + name + "' is used twice"));
            }
            if (isBlank(output.path())) {
                problems.add(new Violation("outputs[" + i + "].path", "Path is required"));
            } else if (lookup.type() == LookupType.URL_GET && !output.path().strip().startsWith("$")) {
                problems.add(new Violation("outputs[" + i + "].path", "A JsonPath starts with $, for example $.data.balance.amount"));
            }
        }
    }

    // ----- SQL -----

    private void validateSql(AIAgentLookupDefinition lookup, List<Violation> problems) {
        if (!isBlank(lookup.urlTemplate())) {
            problems.add(new Violation("urlTemplate", "A SQL lookup cannot have a URL template"));
        }
        if (!lookup.headers().isEmpty()) {
            problems.add(new Violation("headers", "A SQL lookup cannot have request headers"));
        }
        if (isBlank(lookup.dataSource()) || !properties.sqlDataSources().contains(lookup.dataSource())) {
            problems.add(new Violation("dataSource", "Data source must be one of " + properties.sqlDataSources()));
        }
        String sqlProblem = sqlProblem(lookup.sql());
        if (sqlProblem != null) {
            problems.add(new Violation("sqlQuery", sqlProblem));
        }
    }

    /** The first thing wrong with the SQL, or null. The regex checks are a hint; the read-only transaction is the real guard. */
    private String sqlProblem(String raw) {
        if (isBlank(raw)) {
            return "SQL is required";
        }
        String sql = raw.strip();
        if (sql.contains(";")) {
            return "The SQL must be one statement (no ';')";
        }
        if (!SELECT_START.matcher(sql).matches()) {
            return "The SQL must start with SELECT or WITH";
        }
        if (SQL_OBFUSCATION.matcher(sql).find()) {
            return "The SQL may not contain comments, '$' or '\\'";
        }
        String withoutLiterals = SQL_LITERAL.matcher(sql).replaceAll("''");
        Matcher write = SQL_WRITE.matcher(withoutLiterals);
        if (write.find()) {
            return "The SQL may only read data; '" + write.group().toLowerCase(Locale.ROOT) + "' is not allowed";
        }
        Matcher function = SQL_FUNCTION.matcher(withoutLiterals);
        if (function.find()) {
            return "The SQL may not call '" + function.group().toLowerCase(Locale.ROOT) + "'";
        }
        if (SQL_CONFIG_TABLE.matcher(withoutLiterals).find()) {
            return "The SQL may not read the lookup configuration";
        }
        return namedBindsProblem(sql);
    }

    /** Only named binds (:name) are allowed; a positional ? would not be bound by name at run time. */
    private static String namedBindsProblem(String sql) {
        try {
            if (AIAgentLookupInputUtil.sqlBinds(sql).hasPositional()) {
                return "The SQL may only use named inputs (:name), not ?";
            }
            return null;
        } catch (InvalidDataAccessApiUsageException e) {
            return "The SQL may only use named inputs (:name), not ?";
        }
    }

    // ----- URL -----

    private void validateUrl(AIAgentLookupDefinition lookup, List<Violation> problems) {
        if (!isBlank(lookup.sql())) {
            problems.add(new Violation("sqlQuery", "A URL lookup cannot have SQL"));
        }
        if (!isBlank(lookup.dataSource())) {
            problems.add(new Violation("dataSource", "A URL lookup cannot have a data source"));
        }
        String urlProblem = urlProblem(lookup.urlTemplate());
        if (urlProblem != null) {
            problems.add(new Violation("urlTemplate", urlProblem));
        }
        validateHeaders(lookup.headers(), problems);
    }

    private static String urlProblem(String raw) {
        if (isBlank(raw)) {
            return "URL is required";
        }
        String template = raw.strip();
        if (template.length() > URL_MAX_LENGTH) {
            return "URL may be at most " + URL_MAX_LENGTH + " characters";
        }
        // The model fills the placeholders, so it must never choose where the secret headers are sent.
        int schemeEnd = template.indexOf("//");
        if (schemeEnd >= 0) {
            String authority = template.substring(schemeEnd + 2);
            int end = authority.length();
            for (char stop : new char[]{'/', '?', '#'}) {
                int at = authority.indexOf(stop);
                if (at >= 0 && at < end) {
                    end = at;
                }
            }
            if (template.substring(0, schemeEnd).contains("{") || authority.substring(0, end).contains("{")) {
                return "Placeholders are only allowed in the path and query of the URL";
            }
        }
        URI uri;
        try {
            uri = URI.create(PLACEHOLDER.matcher(template).replaceAll("x"));
        } catch (IllegalArgumentException e) {
            return "The URL is not valid";
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")) || uri.getHost() == null) {
            return "The URL must start with http:// or https:// and have a host";
        }
        if (uri.getUserInfo() != null) {
            return "Put credentials in a secret request header, not in the URL";
        }
        return null;
    }

    private static void validateHeaders(List<AIAgentLookupHeader> headers, List<Violation> problems) {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < headers.size(); i++) {
            AIAgentLookupHeader header = headers.get(i);
            String name = header.name() == null ? "" : header.name().strip();
            if (name.isEmpty()) {
                problems.add(new Violation("headers[" + i + "].name", "Header name is required"));
            } else if (!HEADER_NAME.matcher(name).matches()) {
                problems.add(new Violation("headers[" + i + "].name", "Header name '" + name + "' is not valid"));
            } else if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                problems.add(new Violation("headers[" + i + "].name", "Header '" + name + "' is listed twice"));
            }
            if (isBlank(header.value())) {
                problems.add(new Violation("headers[" + i + "].value", "Header value is required"));
            } else if (header.value().indexOf('\r') >= 0 || header.value().indexOf('\n') >= 0) {
                problems.add(new Violation("headers[" + i + "].value", "Header value cannot contain line breaks"));
            }
        }
    }

    // ----- inputs (both types) -----

    private static void validateInputNames(AIAgentLookupDefinition lookup, List<Violation> problems) {
        String field = lookup.type() == LookupType.SQL ? "sqlQuery" : "urlTemplate";
        boolean alreadyReported = problems.stream().anyMatch(p -> p.field().equals(field));
        if (alreadyReported) {
            return;
        }
        for (String name : AIAgentLookupInputUtil.rawNames(lookup)) {
            if (!AIAgentLookupInputUtil.INPUT_NAME.matcher(name).matches()) {
                problems.add(new Violation(field, "Input name '" + name + "' must be letters, digits and underscores, starting with a letter (up to 60)"));
                return;
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
