package com.example.gptlivecallplayground.lookup;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class AIAgentLookupService {
    private static final int DEFAULT_TIMEOUT_MS = 3000;

    private final AIAgentLookupRepository repository;
    private final AIAgentLookupCodec codec;
    private final AIAgentLookupValidator validator;
    private final JdbcClient jdbc;

    public AIAgentLookupService(AIAgentLookupRepository repository, AIAgentLookupCodec codec,
                                AIAgentLookupValidator validator, JdbcClient jdbc) {
        this.repository = repository;
        this.codec = codec;
        this.validator = validator;
        this.jdbc = jdbc;
    }

    /** One row of the lookups list. */
    public record Row(AIAgentLookup lookup, String target, List<AIAgentLookupInput> inputs, List<String> usedBy) {
    }

    public List<AIAgentLookup> list() {
        return repository.findAllByOrderByNameAsc();
    }

    public AIAgentLookup get(Long id) {
        return repository.findById(id).orElseThrow(() -> new NoSuchElementException("Lookup " + id + " not found"));
    }

    public Optional<AIAgentLookup> find(Long id) {
        return id == null ? Optional.empty() : repository.findById(id);
    }

    public List<Row> rows() {
        return list().stream().map(lookup -> new Row(lookup, target(lookup), inputs(lookup), usedIn(lookup.getId()))).toList();
    }

    public List<AIAgentLookupInput> inputs(AIAgentLookup lookup) {
        return AIAgentLookupInputUtil.parse(codec.toDefinition(lookup));
    }

    /** Inputs of every lookup by id, for the tool screen (which shows what the selected lookup needs). */
    public Map<Long, List<AIAgentLookupInput>> inputsById() {
        Map<Long, List<AIAgentLookupInput>> byId = new LinkedHashMap<>();
        list().forEach(lookup -> byId.put(lookup.getId(), inputs(lookup)));
        return byId;
    }

    /** The host of a URL lookup, or the data source of a SQL lookup. */
    public static String target(AIAgentLookup lookup) {
        if (lookup.getLookupType() == LookupType.SQL) {
            return lookup.getDataSource();
        }
        String url = lookup.getUrlTemplate();
        if (url == null) {
            return "";
        }
        int start = url.indexOf("//");
        String rest = start >= 0 ? url.substring(start + 2) : url;
        int end = rest.length();
        for (char stop : new char[]{'/', '?', '#'}) {
            int at = rest.indexOf(stop);
            if (at >= 0 && at < end) {
                end = at;
            }
        }
        return rest.substring(0, end);
    }

    /** Names of the tools that select this lookup. */
    public List<String> usedIn(Long lookupId) {
        return jdbc.sql("SELECT name FROM backend_tool WHERE lookup_id = :id ORDER BY name")
                .param("id", lookupId).query(String.class).list();
    }

    public AIAgentLookupForm newForm() {
        AIAgentLookupForm form = new AIAgentLookupForm();
        form.getHeaders().add(blankHeader("Accept", "application/json"));
        form.getOutputs().add(new AIAgentLookupForm.Output());
        return form;
    }

    /** The stored lookup as form values. A secret header's value is never put on the form; only "value set". */
    public AIAgentLookupForm toForm(Long id) {
        AIAgentLookup lookup = get(id);
        AIAgentLookupForm form = new AIAgentLookupForm();
        form.setId(lookup.getId());
        form.setName(lookup.getName());
        form.setDescription(lookup.getDescription());
        form.setType(lookup.getLookupType());
        form.setDataSource(lookup.getDataSource());
        form.setSqlQuery(lookup.getSqlQuery());
        form.setUrlTemplate(lookup.getUrlTemplate());
        form.setTimeoutMs(lookup.getTimeoutMs());
        for (AIAgentLookupHeaderUtil.View view : AIAgentLookupHeaderUtil.toViews(codec.headers(lookup))) {
            AIAgentLookupForm.Header row = new AIAgentLookupForm.Header();
            row.setName(view.name());
            row.setValue(view.value());
            row.setSecret(view.secret());
            row.setValueSet(view.valueSet());
            form.getHeaders().add(row);
        }
        for (AIAgentLookupOutput output : codec.outputs(lookup)) {
            AIAgentLookupForm.Output row = new AIAgentLookupForm.Output();
            row.setName(output.name());
            row.setPath(output.path());
            form.getOutputs().add(row);
        }
        return form;
    }

    /**
     * Makes a form that failed validation safe to show again: secret values are cleared, and "value set" is taken from
     * what is stored (never from what the browser sent).
     */
    public void sanitizeForRedisplay(AIAgentLookupForm form) {
        List<AIAgentLookupHeader> stored = form.getId() == null ? List.of() : codec.headers(get(form.getId()));
        for (AIAgentLookupForm.Header row : form.getHeaders()) {
            if (row.isSecret()) {
                row.setValue(null);
                row.setValueSet(AIAgentLookupHeaderUtil.valueSet(stored, row.getName()));
            } else {
                row.setValueSet(false);
            }
        }
    }

    @Transactional
    public AIAgentLookup save(AIAgentLookupForm form) {
        AIAgentLookup lookup;
        List<AIAgentLookupHeader> stored;
        LookupType type;
        if (form.getId() == null) {
            type = form.getType();
            lookup = type == null ? null : new AIAgentLookup(type);
            stored = List.of();
        } else {
            lookup = get(form.getId());
            type = lookup.getLookupType();      // the type cannot change after create
            stored = codec.headers(lookup);
        }

        List<AIAgentLookupHeader> submitted = new ArrayList<>();
        for (AIAgentLookupForm.Header row : form.getHeaders()) {
            submitted.add(new AIAgentLookupHeader(row.getName(), row.getValue(), row.isSecret()));
        }
        List<AIAgentLookupOutput> outputs = form.getOutputs().stream()
                .map(row -> new AIAgentLookupOutput(strip(row.getName()), strip(row.getPath()))).toList();

        // Only the fields of the chosen type count; the other type's fields are hidden on the screen.
        boolean sql = type == LookupType.SQL;
        AIAgentLookupDefinition definition = new AIAgentLookupDefinition(strip(form.getName()), type,
                sql ? blankToNull(form.getDataSource()) : null,
                sql ? form.getSqlQuery() : null,
                sql ? null : blankToNull(form.getUrlTemplate()),
                sql ? List.of() : AIAgentLookupHeaderUtil.mergeSecrets(submitted, stored),
                outputs,
                form.getTimeoutMs() == null ? DEFAULT_TIMEOUT_MS : form.getTimeoutMs());

        List<AIAgentLookupValidator.Violation> problems = new ArrayList<>(validator.validate(definition));
        if (definition.name() != null && !definition.name().isBlank()) {
            repository.findByNameIgnoreCase(definition.name())
                    .filter(other -> !other.getId().equals(form.getId()))
                    .ifPresent(other -> problems.add(new AIAgentLookupValidator.Violation("name",
                            "A lookup named '" + definition.name() + "' already exists")));
        }
        if (!problems.isEmpty() || lookup == null) {
            throw new AIAgentLookupInvalidException(problems);
        }
        codec.apply(definition, form.getDescription(), lookup);
        return repository.save(lookup);
    }

    @Transactional
    public void delete(Long id) {
        List<String> tools = usedIn(id);
        if (!tools.isEmpty()) {
            throw new IllegalStateException("The lookup is used by " + tools + ". Change those tools to another lookup first.");
        }
        repository.deleteById(id);
    }

    private static AIAgentLookupForm.Header blankHeader(String name, String value) {
        AIAgentLookupForm.Header header = new AIAgentLookupForm.Header();
        header.setName(name);
        header.setValue(value);
        return header;
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
