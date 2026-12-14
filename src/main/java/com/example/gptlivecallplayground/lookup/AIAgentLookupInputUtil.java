package com.example.gptlivecallplayground.lookup;

import org.springframework.jdbc.core.namedparam.AbstractSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterUtils;
import org.springframework.jdbc.core.namedparam.ParsedSql;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the inputs of a lookup: the {@code {name}} placeholders of a URL template or the {@code :name} binds of a SQL
 * statement. SQL is parsed with the same Spring parser that binds the values at run time, so {@code ::text} casts and
 * quoted text are skipped here exactly as they are there.
 */
public final class AIAgentLookupInputUtil {
    /** Filled from the call, never by the model. */
    public static final Set<String> CONTEXT_NAMES = Set.of("customerId", "msisdn");
    public static final Pattern INPUT_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,59}");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]*)}");

    private AIAgentLookupInputUtil() {
    }

    public static List<AIAgentLookupInput> parse(AIAgentLookupDefinition definition) {
        return rawNames(definition).stream()
                .map(name -> new AIAgentLookupInput(name, CONTEXT_NAMES.contains(name)))
                .toList();
    }

    /** Input names in order of first use, de-duplicated, not yet checked against {@link #INPUT_NAME}. */
    public static List<String> rawNames(AIAgentLookupDefinition definition) {
        Set<String> names = new LinkedHashSet<>();
        if (definition.type() == LookupType.URL_GET && definition.urlTemplate() != null) {
            Matcher matcher = PLACEHOLDER.matcher(definition.urlTemplate());
            while (matcher.find()) {
                names.add(matcher.group(1).strip());
            }
        } else if (definition.type() == LookupType.SQL && definition.sql() != null) {
            try {
                names.addAll(sqlBinds(definition.sql()).names());
            } catch (RuntimeException e) {
                // an unparsable statement is reported by the validator; it simply has no inputs here
            }
        }
        return List.copyOf(names);
    }

    /**
     * The binds of a SQL statement as Spring's parser sees them.
     *
     * @param names         every named bind, de-duplicated, in order of first use
     * @param positionalCount how many positional {@code ?} placeholders there are (must be 0)
     */
    public record SqlBinds(List<String> names, int positionalCount) {
        public boolean hasPositional() {
            return positionalCount > 0;
        }
    }

    /**
     * Parses with {@link NamedParameterUtils} (the parser that binds at run time) and builds the value array the way a
     * run would. Throws {@code InvalidDataAccessApiUsageException} when named and positional binds are mixed.
     */
    public static SqlBinds sqlBinds(String sql) {
        ParsedSql parsed = NamedParameterUtils.parseSqlStatement(sql);
        Set<String> asked = new LinkedHashSet<>();
        AbstractSqlParameterSource recorder = new AbstractSqlParameterSource() {
            @Override
            public boolean hasValue(String paramName) {
                return true;
            }

            @Override
            public Object getValue(String paramName) {
                asked.add(paramName);
                return "x";
            }
        };
        Object[] values = NamedParameterUtils.buildValueArray(parsed, recorder, null);
        // Mixed named and positional binds make buildValueArray throw. Otherwise a value with no name behind it is a ?.
        return new SqlBinds(List.copyOf(asked), asked.isEmpty() ? values.length : 0);
    }

    /** The inputs the model must supply (everything that is not filled from the call). */
    public static List<AIAgentLookupInput> modelInputs(List<AIAgentLookupInput> inputs) {
        return inputs.stream().filter(input -> !input.context()).toList();
    }
}
