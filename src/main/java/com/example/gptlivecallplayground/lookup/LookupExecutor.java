package com.example.gptlivecallplayground.lookup;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.InvalidPathException;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runs a stored AI Agent Lookup: a GET to a URL (outputs picked with JsonPath) or a SELECT on the data source (outputs
 * are columns of the first row). Never throws: every outcome is a result the model can read.
 *
 * <pre>
 * {"ok":true,"found":true,"result":{...}}
 * {"ok":true,"found":false,"result":{}}
 * {"ok":false,"error":{"code":"timeout","message":"The lookup did not answer within 3000 ms"}}
 * </pre>
 *
 * Error codes: {@code timeout}, {@code upstream_error}, {@code invalid_arguments}, {@code lookup_unavailable}.
 * Messages are short and safe to read to the model: no header values, no stack traces, no response bodies.
 *
 * <p>This is the in-process version of what production does over HTTP. A call is also bounded as a whole: past
 * {@code timeoutMs + 1000} ms the answer is {@code timeout} whatever the lookup is doing.
 */
@Component
public class LookupExecutor {
    private static final Logger log = LoggerFactory.getLogger(LookupExecutor.class);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]*)}");
    private static final long GUARD_EXTRA_MS = 1000;
    private static final String QUERY_CANCELED = "57014";   // statement_timeout (or a cancel)

    private final AIAgentLookupRepository repository;
    private final AIAgentLookupCodec codec;
    private final AIAgentLookupProperties properties;
    private final JsonMapper mapper;
    private final NamedParameterJdbcTemplate queryTemplate;
    private final JdbcTemplate plainTemplate;
    private final TransactionTemplate transaction;
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<Integer, RestClient> clients = new ConcurrentHashMap<>();

    public LookupExecutor(AIAgentLookupRepository repository, AIAgentLookupCodec codec, AIAgentLookupProperties properties,
                          DataSource dataSource, JsonMapper mapper) {
        this.repository = repository;
        this.codec = codec;
        this.properties = properties;
        this.mapper = mapper;
        // The only data source is the playground's own database. A local transaction manager keeps the read-only
        // transaction independent of JPA.
        JdbcTemplate oneRow = new JdbcTemplate(dataSource);
        oneRow.setMaxRows(1);
        this.queryTemplate = new NamedParameterJdbcTemplate(oneRow);
        this.plainTemplate = new JdbcTemplate(dataSource);
        this.transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @PreDestroy
    void shutdown() {
        workers.shutdownNow();
    }

    /** How long the lookup may take, or null when it does not exist. */
    public Integer timeoutMs(Long lookupId) {
        return lookupId == null ? null : repository.findById(lookupId).map(AIAgentLookup::getTimeoutMs).orElse(null);
    }

    /** Like {@link #execute} with the time it took, for the Test panel. */
    public ObjectNode test(Long lookupId, JsonNode arguments, LookupContext context) {
        long started = System.nanoTime();
        ObjectNode result = execute(lookupId, arguments, context);
        result.put("durationMs", (System.nanoTime() - started) / 1_000_000);
        return result;
    }

    public ObjectNode execute(Long lookupId, JsonNode arguments, LookupContext context) {
        try {
            AIAgentLookup lookup = lookupId == null ? null : repository.findById(lookupId).orElse(null);
            if (lookup == null) {
                return error("lookup_unavailable", "The lookup for this tool is not available.");
            }
            AIAgentLookupDefinition definition = codec.toDefinition(lookup);
            int timeoutMs = lookup.getTimeoutMs();

            Future<ObjectNode> run = workers.submit(() -> run(lookup.getId(), definition, arguments, context));
            try {
                return run.get(timeoutMs + GUARD_EXTRA_MS, TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                run.cancel(true);
                return timeout(timeoutMs);
            } catch (InterruptedException e) {
                run.cancel(true);
                Thread.currentThread().interrupt();
                return error("upstream_error", "The lookup was interrupted.");
            } catch (ExecutionException e) {
                log.error("Lookup {} failed unexpectedly", lookupId, e.getCause());
                return error("upstream_error", "The lookup failed unexpectedly.");
            }
        } catch (RuntimeException e) {
            log.error("Lookup {} could not be started", lookupId, e);
            return error("upstream_error", "The lookup failed unexpectedly.");
        }
    }

    private ObjectNode run(Long lookupId, AIAgentLookupDefinition definition, JsonNode arguments, LookupContext context) {
        List<AIAgentLookupInput> inputs = AIAgentLookupInputUtil.parse(definition);
        if (arguments != null) {
            AIAgentLookupInputUtil.CONTEXT_NAMES.stream().filter(arguments::has)
                    .forEach(name -> log.debug("Lookup {}: ignoring '{}' sent by the model; it comes from the call", lookupId, name));
        }
        ObjectNodeOrError<Map<String, Object>> values = values(inputs, arguments, context);
        if (values.error() != null) {
            return values.error();
        }
        int timeoutMs = definition.timeoutMs();
        return definition.type() == LookupType.SQL
                ? runSql(definition, values.value(), timeoutMs)
                : runUrl(definition, values.value(), timeoutMs);
    }

    /** Context inputs from the call, everything else from the model's arguments. A missing value is an error. */
    private ObjectNodeOrError<Map<String, Object>> values(List<AIAgentLookupInput> inputs, JsonNode arguments, LookupContext context) {
        Map<String, Object> values = new TreeMap<>();
        for (AIAgentLookupInput input : inputs) {
            Object value;
            if (input.context()) {
                value = context == null ? null : switch (input.name()) {
                    case "customerId" -> context.customerId();
                    case "msisdn" -> context.msisdn();
                    default -> null;
                };
                if (value == null || value.toString().isBlank()) {
                    return ObjectNodeOrError.failed(error("invalid_arguments", "'" + input.name() + "' is not known for this call."));
                }
            } else {
                JsonNode node = arguments == null ? null : arguments.get(input.name());
                if (node == null || node.isNull() || node.isMissingNode() || (node.isString() && node.asString().isBlank())) {
                    return ObjectNodeOrError.failed(error("invalid_arguments", "Missing value for '" + input.name() + "'."));
                }
                if (node.isString()) {
                    value = node.asString();
                } else if (node.isNumber()) {
                    value = node.isIntegralNumber() ? (Object) node.longValue() : node.decimalValue();
                } else if (node.isBoolean()) {
                    value = node.booleanValue();
                } else {
                    return ObjectNodeOrError.failed(error("invalid_arguments", "'" + input.name() + "' must be text, a number or yes/no."));
                }
            }
            values.put(input.name(), value);
        }
        return ObjectNodeOrError.ok(values);
    }

    // ----- URL_GET -----

    private ObjectNode runUrl(AIAgentLookupDefinition definition, Map<String, Object> values, int timeoutMs) {
        URI uri;
        try {
            uri = URI.create(substitute(definition.urlTemplate(), values));
        } catch (IllegalArgumentException e) {
            return error("upstream_error", "The lookup's URL is not valid.");
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")) || uri.getHost() == null) {
            return error("upstream_error", "The lookup's URL is not valid.");
        }
        List<String> allowed = properties.allowedHosts();
        if (!allowed.isEmpty() && allowed.stream().noneMatch(host -> host.equalsIgnoreCase(uri.getHost()))) {
            return error("upstream_error", "The lookup's host is not allowed.");
        }

        long max = properties.maxResponseBytes();
        Response response;
        try {
            response = client(timeoutMs).get().uri(uri)
                    .headers(headers -> definition.headers().forEach(h -> headers.add(h.name(), h.value())))
                    .exchange((request, reply) -> new Response(reply.getStatusCode().value(), reply.getBody().readNBytes((int) Math.min(max + 1, Integer.MAX_VALUE - 8))));
        } catch (RuntimeException e) {
            // never log the headers or the URL's query: only what kind of failure it was
            if (causedBy(e, HttpTimeoutException.class, java.net.SocketTimeoutException.class)) {
                return timeout(timeoutMs);
            }
            log.warn("Lookup call to host {} failed: {}", uri.getHost(), e.getClass().getSimpleName());
            return error("upstream_error", "The lookup could not reach its service.");
        }

        if (response.status() == 404) {
            return found(false, mapper.createObjectNode());
        }
        if (response.status() < 200 || response.status() > 299) {
            return error("upstream_error", "The service answered with an error (HTTP " + response.status() + ").");
        }
        if (response.body().length > max) {
            return error("upstream_error", "The service's answer is too large.");
        }
        return pick(definition.outputs(), response.body());
    }

    /** Fills each {name} with the URL-encoded value; every reserved character is encoded, so a value cannot add to the URL. */
    private static String substitute(String template, Map<String, Object> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            Object value = values.get(matcher.group(1).strip());
            matcher.appendReplacement(out, Matcher.quoteReplacement(UriUtils.encode(String.valueOf(value), StandardCharsets.UTF_8)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private ObjectNode pick(List<AIAgentLookupOutput> outputs, byte[] body) {
        Object document;
        try {
            // Jackson parses strictly (invalid JSON is an error); JsonPath then reads plain maps and lists
            document = mapper.convertValue(mapper.readTree(body), Object.class);
        } catch (RuntimeException e) {
            return error("upstream_error", "The service's answer is not valid JSON.");
        }
        DocumentContext json = JsonPath.using(Configuration.defaultConfiguration()).parse(document);
        ObjectNode result = mapper.createObjectNode();
        for (AIAgentLookupOutput output : outputs) {
            try {
                put(result, output.name(), json.read(output.path().strip()));
            } catch (PathNotFoundException e) {
                // the response has nothing at this path: the field is left out
            } catch (InvalidPathException e) {
                return error("upstream_error", "The path of output '" + output.name() + "' is not valid.");
            }
        }
        return found(true, result);
    }

    /** One client per timeout: the connect timeout belongs to the HttpClient. No redirects are ever followed. */
    private RestClient client(int timeoutMs) {
        return clients.computeIfAbsent(timeoutMs, ms -> {
            HttpClient http = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofMillis(ms))
                    .build();
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
            factory.setReadTimeout(Duration.ofMillis(ms));
            return RestClient.builder().requestFactory(factory).build();
        });
    }

    private record Response(int status, byte[] body) {
    }

    // ----- SQL -----

    private ObjectNode runSql(AIAgentLookupDefinition definition, Map<String, Object> values, int timeoutMs) {
        if (!properties.sqlDataSources().contains(definition.dataSource())) {
            return error("upstream_error", "The lookup's data source is not available.");
        }
        try {
            Map<String, Object> row = transaction.execute(status -> {
                // The read-only transaction is the real guard; the save-time checks are only a hint.
                // JDBC setQueryTimeout has second granularity, so the limit is a statement_timeout in milliseconds.
                plainTemplate.execute("SET TRANSACTION READ ONLY");
                plainTemplate.execute("SET LOCAL statement_timeout = " + timeoutMs);
                return queryTemplate.query(definition.sql(), new MapSqlParameterSource(values), resultSet -> {
                    if (!resultSet.next()) {
                        return null;
                    }
                    ResultSetMetaData meta = resultSet.getMetaData();
                    Map<String, Object> first = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        first.put(meta.getColumnLabel(i), resultSet.getObject(i));
                    }
                    return first;
                });
            });
            if (row == null) {
                return found(false, mapper.createObjectNode());
            }
            ObjectNode result = mapper.createObjectNode();
            for (AIAgentLookupOutput output : definition.outputs()) {
                String column = output.path().strip();
                if (row.containsKey(column)) {
                    put(result, output.name(), row.get(column));
                }
            }
            return found(true, result);
        } catch (RuntimeException e) {
            if (isStatementTimeout(e)) {
                return timeout(timeoutMs);
            }
            // log the kind of failure only: the SQL error text can echo values
            log.warn("SQL lookup failed: {}", rootSqlState(e));
            return error("upstream_error", "The lookup could not read its data.");
        }
    }

    private static boolean isStatementTimeout(Throwable e) {
        return QUERY_CANCELED.equals(rootSqlState(e));
    }

    private static String rootSqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return e.getClass().getSimpleName();
    }

    // ----- results -----

    private void put(ObjectNode node, String name, Object value) {
        switch (value) {
            case null -> node.putNull(name);
            case java.sql.Date date -> node.put(name, date.toLocalDate().toString());
            case Timestamp timestamp -> node.put(name, timestamp.toInstant().toString());
            case OffsetDateTime time -> node.put(name, time.toInstant().toString());
            case java.time.temporal.TemporalAccessor temporal -> node.put(name, temporal.toString());
            case String text -> node.put(name, text);
            case Number number -> node.set(name, mapper.valueToTree(number));
            case Boolean bool -> node.put(name, bool);
            case Map<?, ?> map -> node.set(name, mapper.valueToTree(map));
            case List<?> list -> node.set(name, mapper.valueToTree(list));
            default -> node.put(name, value.toString());
        }
    }

    private ObjectNode found(boolean found, ObjectNode result) {
        ObjectNode node = mapper.createObjectNode();
        node.put("ok", true);
        node.put("found", found);
        node.set("result", result);
        return node;
    }

    private ObjectNode timeout(int timeoutMs) {
        return error("timeout", "The lookup did not answer within " + timeoutMs + " ms");
    }

    private ObjectNode error(String code, String message) {
        ObjectNode node = mapper.createObjectNode();
        node.put("ok", false);
        ObjectNode error = node.putObject("error");
        error.put("code", code);
        error.put("message", message);
        return node;
    }

    private static boolean causedBy(Throwable e, Class<?>... types) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            for (Class<?> type : types) {
                if (type.isInstance(t)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Either a value or the error result to return instead. */
    private record ObjectNodeOrError<T>(T value, ObjectNode error) {
        static <T> ObjectNodeOrError<T> ok(T value) {
            return new ObjectNodeOrError<>(value, null);
        }

        static <T> ObjectNodeOrError<T> failed(ObjectNode error) {
            return new ObjectNodeOrError<>(null, error);
        }
    }
}
