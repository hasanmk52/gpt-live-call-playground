package com.example.gptlivecallplayground.lookup;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A stored lookup. Headers and outputs are JSON text; {@link AIAgentLookupCodec} converts them. */
@Entity
@Table(name = "ai_agent_lookup")
public class AIAgentLookup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String description = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "lookup_type", updatable = false)
    private LookupType lookupType;

    @Column(name = "data_source")
    private String dataSource;

    @Column(name = "sql_query")
    private String sqlQuery;

    @Column(name = "url_template")
    private String urlTemplate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_headers")
    private String requestHeaders;

    @JdbcTypeCode(SqlTypes.JSON)
    private String outputs = "[]";

    @Column(name = "timeout_ms")
    private int timeoutMs = 3000;

    protected AIAgentLookup() {
    }

    public AIAgentLookup(LookupType lookupType) {
        this.lookupType = lookupType;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LookupType getLookupType() { return lookupType; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public String getSqlQuery() { return sqlQuery; }
    public void setSqlQuery(String sqlQuery) { this.sqlQuery = sqlQuery; }
    public String getUrlTemplate() { return urlTemplate; }
    public void setUrlTemplate(String urlTemplate) { this.urlTemplate = urlTemplate; }
    public String getRequestHeaders() { return requestHeaders; }
    public void setRequestHeaders(String requestHeaders) { this.requestHeaders = requestHeaders; }
    public String getOutputs() { return outputs; }
    public void setOutputs(String outputs) { this.outputs = outputs; }
    public int getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
}
