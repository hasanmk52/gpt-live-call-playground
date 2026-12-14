package com.example.gptlivecallplayground.lookup;

import java.util.ArrayList;
import java.util.List;

/** Binds the lookup screen. The rules are in {@link AIAgentLookupValidator}; this only carries the values. */
public class AIAgentLookupForm {
    private Long id;
    private String name;
    private String description = "";
    private LookupType type = LookupType.URL_GET;
    private String dataSource;
    private String sqlQuery;
    private String urlTemplate;
    private Integer timeoutMs = 3000;
    private List<Header> headers = new ArrayList<>();
    private List<Output> outputs = new ArrayList<>();

    public static class Header {
        private String name;
        private String value;
        private boolean secret;
        /** Display only: a value is stored for this secret header. Never read back from the request. */
        private boolean valueSet;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public boolean isSecret() { return secret; }
        public void setSecret(boolean secret) { this.secret = secret; }
        public boolean isValueSet() { return valueSet; }
        public void setValueSet(boolean valueSet) { this.valueSet = valueSet; }
    }

    public static class Output {
        private String name;
        private String path;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LookupType getType() { return type; }
    public void setType(LookupType type) { this.type = type; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public String getSqlQuery() { return sqlQuery; }
    public void setSqlQuery(String sqlQuery) { this.sqlQuery = sqlQuery; }
    public String getUrlTemplate() { return urlTemplate; }
    public void setUrlTemplate(String urlTemplate) { this.urlTemplate = urlTemplate; }
    public Integer getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(Integer timeoutMs) { this.timeoutMs = timeoutMs; }
    public List<Header> getHeaders() { return headers; }
    public void setHeaders(List<Header> headers) { this.headers = headers; }
    public List<Output> getOutputs() { return outputs; }
    public void setOutputs(List<Output> outputs) { this.outputs = outputs; }
}
