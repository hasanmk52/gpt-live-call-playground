-- AI Agent Lookup: a configured object that says how a backend tool gets its answer
-- (a GET to a URL, or a SELECT on a data source). A tool selects one lookup instead of needing a Java handler.
CREATE TABLE ai_agent_lookup (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(128) NOT NULL UNIQUE,
    description     TEXT NOT NULL DEFAULT '',
    lookup_type     VARCHAR(20)  NOT NULL CHECK (lookup_type IN ('URL_GET','SQL')),
    data_source     VARCHAR(64),           -- SQL only
    sql_query       TEXT,                  -- SQL only
    url_template    VARCHAR(2000),         -- URL_GET only
    request_headers JSONB,                 -- [{name, value, secret}]  URL_GET only
    outputs         JSONB NOT NULL,        -- [{name, path}]
    timeout_ms      INTEGER NOT NULL DEFAULT 3000 CHECK (timeout_ms BETWEEN 100 AND 8000)
);

ALTER TABLE backend_tool   ADD COLUMN lookup_id BIGINT REFERENCES ai_agent_lookup (id);
ALTER TABLE tool_execution ADD COLUMN lookup_id BIGINT;

-- the playground has no callee number today; lookups can ask for it as the context input "msisdn"
ALTER TABLE sample_customer ADD COLUMN msisdn VARCHAR(20);

-- stands in for a table of the customer's real systems; the SQL lookups and the mock billing endpoint read it
CREATE TABLE demo_account (
    account_no  VARCHAR(20) PRIMARY KEY,
    customer_id VARCHAR(40) NOT NULL,   -- VARCHAR on purpose: context values are bound as strings
    balance     NUMERIC(10,2) NOT NULL,
    currency    VARCHAR(3) NOT NULL,
    due_date    DATE
);
