-- Split the merged agent configuration into reusable contexts (System / Customer info / FAQ),
-- bundled by call contexts, which an AI agent call picks in order.

CREATE TABLE system_context (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(120) NOT NULL,
    description  TEXT         NOT NULL DEFAULT '',
    instructions TEXT         NOT NULL,
    src_agent_id BIGINT                                  -- temporary, used only while migrating
);

CREATE TABLE customer_info_context (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(120) NOT NULL,
    description  TEXT         NOT NULL DEFAULT '',
    template     TEXT         NOT NULL,
    src_agent_id BIGINT
);

CREATE TABLE faq_context (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(120) NOT NULL,
    description  TEXT         NOT NULL DEFAULT '',
    intro        TEXT         NOT NULL DEFAULT '',
    src_agent_id BIGINT
);

CREATE TABLE faq_context_item (
    id             BIGSERIAL PRIMARY KEY,
    faq_context_id BIGINT NOT NULL REFERENCES faq_context (id) ON DELETE CASCADE,
    position       INT    NOT NULL,
    question       TEXT   NOT NULL,
    answer         TEXT   NOT NULL
);

CREATE TABLE call_context (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(120) NOT NULL,
    description  TEXT         NOT NULL DEFAULT '',
    src_agent_id BIGINT
);

-- ordered pick lists: "position" keeps the order the user picked the sections in
CREATE TABLE call_context_system (
    call_context_id   BIGINT NOT NULL REFERENCES call_context (id) ON DELETE CASCADE,
    position          INT    NOT NULL,
    system_context_id BIGINT NOT NULL REFERENCES system_context (id),
    PRIMARY KEY (call_context_id, position)
);

CREATE TABLE call_context_customer_info (
    call_context_id          BIGINT NOT NULL REFERENCES call_context (id) ON DELETE CASCADE,
    position                 INT    NOT NULL,
    customer_info_context_id BIGINT NOT NULL REFERENCES customer_info_context (id),
    PRIMARY KEY (call_context_id, position)
);

CREATE TABLE call_context_faq (
    call_context_id BIGINT NOT NULL REFERENCES call_context (id) ON DELETE CASCADE,
    position        INT    NOT NULL,
    faq_context_id  BIGINT NOT NULL REFERENCES faq_context (id),
    PRIMARY KEY (call_context_id, position)
);

CREATE TABLE call_context_tool (
    call_context_id BIGINT NOT NULL REFERENCES call_context (id) ON DELETE CASCADE,
    tool_id         BIGINT NOT NULL REFERENCES backend_tool (id),
    PRIMARY KEY (call_context_id, tool_id)
);

CREATE TABLE agent_call_context (
    agent_call_id   BIGINT NOT NULL REFERENCES agent_call (id) ON DELETE CASCADE,
    position        INT    NOT NULL,
    call_context_id BIGINT NOT NULL REFERENCES call_context (id),
    PRIMARY KEY (agent_call_id, position)
);

-- Migrate every existing agent: its text becomes one context of each kind, bundled by one call context -------------
INSERT INTO system_context (name, description, instructions, src_agent_id)
SELECT CASE WHEN a.name = 'Upgrade offer call' THEN 'Default customer care' ELSE a.name || ' - system' END,
       'Tone, greeting and how to end the call.', a.system_instructions, a.id
FROM agent_call a;

INSERT INTO customer_info_context (name, description, template, src_agent_id)
SELECT CASE WHEN a.name = 'Upgrade offer call' THEN 'Subscriber details' ELSE a.name || ' - customer info' END,
       'Name, package and subscription dates of the customer.', a.customer_info_template, a.id
FROM agent_call a;

INSERT INTO faq_context (name, description, intro, src_agent_id)
SELECT CASE WHEN a.name = 'Upgrade offer call' THEN 'Billing and packages' ELSE a.name || ' - FAQ' END,
       'Common questions about packages, prices and billing dates.', a.faq_intro, a.id
FROM agent_call a;

INSERT INTO faq_context_item (faq_context_id, position, question, answer)
SELECT f.id, i.position, i.question, i.answer
FROM faq_context f
         JOIN agent_call_faq i ON i.agent_call_id = f.src_agent_id;

INSERT INTO call_context (name, description, src_agent_id)
SELECT CASE WHEN a.name = 'Upgrade offer call' THEN 'Upgrade campaign' ELSE a.name || ' - context' END,
       a.description, a.id
FROM agent_call a;

INSERT INTO call_context_system (call_context_id, position, system_context_id)
SELECT c.id, 0, s.id FROM call_context c JOIN system_context s ON s.src_agent_id = c.src_agent_id;

INSERT INTO call_context_customer_info (call_context_id, position, customer_info_context_id)
SELECT c.id, 0, s.id FROM call_context c JOIN customer_info_context s ON s.src_agent_id = c.src_agent_id;

INSERT INTO call_context_faq (call_context_id, position, faq_context_id)
SELECT c.id, 0, s.id FROM call_context c JOIN faq_context s ON s.src_agent_id = c.src_agent_id;

INSERT INTO call_context_tool (call_context_id, tool_id)
SELECT c.id, t.tool_id FROM call_context c JOIN agent_call_tool t ON t.agent_call_id = c.src_agent_id;

INSERT INTO agent_call_context (agent_call_id, position, call_context_id)
SELECT c.src_agent_id, 0, c.id FROM call_context c;

-- Clean up: temporary columns and the old per-agent text/FAQ/tool/customer storage ---------------------------------
ALTER TABLE system_context DROP COLUMN src_agent_id;
ALTER TABLE customer_info_context DROP COLUMN src_agent_id;
ALTER TABLE faq_context DROP COLUMN src_agent_id;
ALTER TABLE call_context DROP COLUMN src_agent_id;

DROP TABLE agent_call_faq;
DROP TABLE agent_call_tool;
ALTER TABLE agent_call DROP COLUMN system_instructions;
ALTER TABLE agent_call DROP COLUMN customer_info_template;
ALTER TABLE agent_call DROP COLUMN faq_intro;
ALTER TABLE agent_call DROP COLUMN sample_customer_id;
