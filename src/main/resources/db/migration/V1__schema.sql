-- Mock business data used by the sample tools ---------------------------------------------------
CREATE TABLE tv_package (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(80)    NOT NULL UNIQUE,
    description     TEXT           NOT NULL,
    monthly_price   NUMERIC(10, 2) NOT NULL,
    currency        VARCHAR(3)        NOT NULL DEFAULT 'USD',
    billing_period  VARCHAR(20)    NOT NULL DEFAULT 'monthly',
    features        TEXT           NOT NULL
);

CREATE TABLE channel (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(80) NOT NULL UNIQUE,
    category  VARCHAR(40) NOT NULL
);

CREATE TABLE package_channel (
    package_id BIGINT NOT NULL REFERENCES tv_package (id) ON DELETE CASCADE,
    channel_id BIGINT NOT NULL REFERENCES channel (id) ON DELETE CASCADE,
    PRIMARY KEY (package_id, channel_id)
);

CREATE TABLE sample_customer (
    id                  BIGSERIAL PRIMARY KEY,
    label               VARCHAR(120) NOT NULL,
    name                VARCHAR(120) NOT NULL,
    package_name        VARCHAR(80)  NOT NULL,
    subscription_status VARCHAR(40)  NOT NULL,
    expiry_date         DATE         NOT NULL,
    account_number      VARCHAR(20)  NOT NULL UNIQUE
);

CREATE TABLE account (
    id             BIGSERIAL PRIMARY KEY,
    account_number VARCHAR(20)    NOT NULL UNIQUE,
    holder_name    VARCHAR(120)   NOT NULL,
    balance        NUMERIC(10, 2) NOT NULL,
    currency       VARCHAR(3)        NOT NULL DEFAULT 'USD',
    due_date       DATE,
    last_payment   NUMERIC(10, 2),
    last_payment_date DATE
);

-- Database-driven tool definitions -------------------------------------------------------------------
CREATE TABLE backend_tool (
    id                BIGSERIAL PRIMARY KEY,
    technical_name    VARCHAR(64)  NOT NULL UNIQUE CHECK (technical_name ~ '^[a-z][a-z0-9_]*$'),
    name              VARCHAR(120) NOT NULL,
    description       TEXT         NOT NULL DEFAULT '',
    what_it_does      TEXT         NOT NULL,
    use_when          TEXT         NOT NULL DEFAULT '',
    tool_type         VARCHAR(10)  NOT NULL CHECK (tool_type IN ('LOOKUP', 'ACTION')),
    parameters_schema JSONB        NOT NULL,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE
);

-- Agent configuration (System + Customer info + FAQ sections concatenated into the voice instructions) ----------
CREATE TABLE agent_call (
    id                     BIGSERIAL PRIMARY KEY,
    name                   VARCHAR(120) NOT NULL,
    description            TEXT         NOT NULL DEFAULT '',
    system_instructions    TEXT         NOT NULL,
    customer_info_template TEXT         NOT NULL,
    faq_intro              TEXT         NOT NULL DEFAULT '',
    live_model             VARCHAR(60)  NOT NULL,
    voice                  VARCHAR(40)  NOT NULL,
    backend_model          VARCHAR(60)  NOT NULL,
    reasoning_effort       VARCHAR(20)  NOT NULL,
    service_tier           VARCHAR(20)  NOT NULL DEFAULT 'auto',
    sample_customer_id     BIGINT REFERENCES sample_customer (id)
);

CREATE TABLE agent_call_faq (
    id            BIGSERIAL PRIMARY KEY,
    agent_call_id BIGINT NOT NULL REFERENCES agent_call (id) ON DELETE CASCADE,
    position      INT    NOT NULL,
    question      TEXT   NOT NULL,
    answer        TEXT   NOT NULL
);

CREATE TABLE agent_call_tool (
    agent_call_id BIGINT NOT NULL REFERENCES agent_call (id) ON DELETE CASCADE,
    tool_id       BIGINT NOT NULL REFERENCES backend_tool (id),
    PRIMARY KEY (agent_call_id, tool_id)
);

-- Runtime logs: sessions, events and tool executions ---------------------------------------------------------
CREATE TABLE live_session (
    id            VARCHAR(100) PRIMARY KEY,           -- opaque OpenAI session id
    agent_call_id BIGINT REFERENCES agent_call (id) ON DELETE SET NULL,
    started_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at     TIMESTAMPTZ,
    close_reason  VARCHAR(60),
    usage_seconds INT
);

CREATE TABLE session_event (
    id            BIGSERIAL PRIMARY KEY,
    session_id    VARCHAR(100) NOT NULL REFERENCES live_session (id) ON DELETE CASCADE,
    seq           BIGINT       NOT NULL,
    occurred_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    direction     VARCHAR(10)  NOT NULL,               -- IN (from OpenAI) / OUT (to OpenAI) / SYSTEM
    category      VARCHAR(20)  NOT NULL,               -- SESSION, DELEGATION, TOOL, TRANSCRIPT, ERROR, OTHER
    event_type    VARCHAR(120) NOT NULL,
    delegation_id VARCHAR(120),
    summary       TEXT,
    payload       JSONB
);
CREATE INDEX idx_session_event_session ON session_event (session_id, seq);

CREATE TABLE tool_execution (
    id          BIGSERIAL PRIMARY KEY,
    session_id  VARCHAR(100) NOT NULL REFERENCES live_session (id) ON DELETE CASCADE,
    call_id     VARCHAR(120) NOT NULL,
    tool_name   VARCHAR(80)  NOT NULL,
    arguments   TEXT,
    result      TEXT,
    status      VARCHAR(20)  NOT NULL,                  -- RUNNING, OK, ERROR
    error_code  VARCHAR(60),
    started_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    duration_ms BIGINT,
    UNIQUE (session_id, call_id)
);
