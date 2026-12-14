# GPT Live Call Playground

A single Spring Boot application that lets you hold a **real voice conversation in the browser** with OpenAI
**GPT-Live** (`gpt-live-1`) using **Responses delegation**. When the delegated backend model decides it needs data, it emits
function calls; the **Spring Boot backend** executes the matching Java tool (definitions live in PostgreSQL), sends the
`function_call_output` back, resumes the delegated response, and GPT-Live speaks the answer.

- Java 25, Spring Boot 4.0.x, Maven, Thymeleaf, vanilla JS, Spring Data JPA, Flyway, PostgreSQL
- Browser WebRTC for audio; the OpenAI API key **never** leaves the server
- No mocks: sessions, WebRTC and tool calls are real (unit tests use event JSON shaped like the documented envelopes)

## How it works

```
Browser                         Spring Boot backend                       OpenAI GPT-Live
  │ mic + data channel                │                                          │
  │ "oai-events" + SDP offer ───────► │ POST /api/live/sessions                  │
  │                                   │ ── POST /v1/live/sessions ─────────────► │ (session + delegation:responses
  │                                   │ ◄─ 201 {session.id, transport.sdp} ───── │  + tools from PostgreSQL)
  │                                   │ ── wss …/live/sessions/{id}/attach ────► │ "sideband" control connection
  │ ◄─ SDP answer ────────────────────│                                          │
  │ ═════ audio over WebRTC ══════════════════════════════════════════════════► │
  │ ◄ captions on data channel        │ ◄─ response.event{ response.output_item.done (function_call) }
  │   (display only)                  │    run Java tool → response.item.create(function_call_output)
  │                                   │    → response.create (resume) ─────────► │ speaks the answer
```

**Execution ownership:** the backend sideband is the *only* place tools run. The browser also receives the same events on
its data channel, but only renders captions; it never executes business tools.

| Package | Responsibility |
|---|---|
| `live` | Session creation (`LiveSessionClient`), sideband WebSocket (`SidebandConnection`), session lifecycle (`LiveSessionService`), **`DelegationEventProcessor`** (the delegation loop), event log/SSE |
| `tools` | `ToolDefinition` (DB), `ToolRegistry` (only enabled definitions **with a lookup** are exposed), `ArgumentValidator`, `ToolExecutor` (runs the tool's lookup) |
| `lookup` | **AI Agent Lookups**: how a tool gets its answer (GET a URL, or SELECT on the data source). `AIAgentLookupValidator` (save rules), `LookupExecutor` (runs one), `AIAgentLookupController` (screens) and the Test API |
| `mock` | Demo-only mock billing API (`/mock/billing/**`) that the "Account balance (billing API)" lookup calls |
| `agent` | AI Agent Call (ordered call contexts, voice, backend model/effort) and `PromptAssembler` (sections → instructions) |
| `context` | System / Customer info / FAQ contexts and call contexts (reusable bundles with tools), `CallResolver` |
| `customer` | Sample customers (picked on the Playground) and the `{{variables}}` preview data |
| `web` | Playground + debug controllers and JSON API |

### Delegation event handling
- Events arrive as `{"type":"response.event","delegation_id":…,"event":{…}}`; dispatch is on `event.type`.
- A call is acted on **only** when nested `response.output_item.done` delivers the finished `function_call` item
  (`name`, `call_id`, `arguments`) — never on `…arguments.done` alone.
- Per call: validate → run the tool's lookup → send `response.item.create` (`function_call_output`). Once the response has
  `response.completed` **and** every call has an output, send exactly one `response.create`. Repeats for follow-up calls.
- Deduplication: sideband replays (3 s) are dropped by `event_id`; a call is executed once per `call_id`
  (in memory, and durably via the unique `(session_id, call_id)` in `tool_execution`).
- Unknown tool / bad JSON / schema violation / lookup error (`timeout`, `upstream_error`, …) → a structured error output is sent so the model can explain it.
- A call may run at most 20 lookups (`ai-agent-lookup.max-tool-calls-per-call`); past that the model is told `limit_reached`. A result that arrives after the session closed is dropped.

## Prerequisites
- **JDK 25** (e.g. Temurin 25)
- **PostgreSQL** running locally (tested with the default port 5432)
- An **OpenAI API key with GPT-Live access** and a browser with a microphone (Chrome recommended)

## Quick start: what you need to provide to run the app

Nothing secret is stored in this repo. Everything below is supplied through **environment variables** at run time.

| Variable | Required? | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | **Yes** | Your OpenAI API key (with GPT-Live access). Without it the Playground shows an error banner and calls fail. It stays on the server and is never sent to the browser. |
| `DB_URL` | No | JDBC URL. Default `jdbc:postgresql://localhost:5432/gpt_live_call_playground` |
| `DB_USERNAME` | No | DB user. Default: your OS user |
| `DB_PASSWORD` | Only if your DB needs one | DB password. Default: empty |
| `APP_AUTH_ENABLED` | No | Set `true` to put an HTTP Basic login in front of the whole app (use this when exposing it via a tunnel). Default `false` |
| `APP_PASSWORD` | **Yes if `APP_AUTH_ENABLED=true`** | The app login password. If left empty, a random one is generated and printed in the log |
| `APP_USERNAME` | No | App login username. Default `demo` |
| `BACKEND_INCLUDE_CUSTOMER_INFO` | No | `true` also sends the Customer info to the backend (tool-selection) model. Default `false` |
| `BACKEND_INCLUDE_FAQ` | No | `true` also sends the FAQ to the backend (tool-selection) model. Default `false` |

Run the whole app (backend and UI are one Spring Boot application, so there is nothing separate to start):

```bash
createdb gpt_live_call_playground       # one-time: Flyway creates the tables and sample data on first start

export OPENAI_API_KEY=sk-...                # required
# export DB_USERNAME=... DB_PASSWORD=...    # only if your PostgreSQL needs credentials

# optional: require a login (recommended if you expose the app through a tunnel)
# export APP_AUTH_ENABLED=true APP_USERNAME=demo APP_PASSWORD=choose-a-password

# optional: pass extra context to the backend (tool-selection) model
# export BACKEND_INCLUDE_CUSTOMER_INFO=true BACKEND_INCLUDE_FAQ=true

./mvnw spring-boot:run                      # then open http://localhost:8080
```

Use `http://localhost:8080` (or HTTPS) so the browser allows the microphone.

## PostgreSQL setup
```bash
createdb gpt_live_call_playground
```
Defaults (override with environment variables):

| Variable | Default |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/gpt_live_call_playground` |
| `DB_USERNAME` | your OS user (`user.name`) |
| `DB_PASSWORD` | empty |

If your database needs a password/role, e.g.:
```bash
psql -c "create role gptlive login password 'gptlive'" && createdb -O gptlive gpt_live_call_playground
export DB_USERNAME=gptlive DB_PASSWORD=gptlive
```
Flyway creates the schema and sample data on first start (`V1` schema, `V2` packages/channels/customers/accounts,
`V3` the three tools, `V4` a default "Upgrade offer call" agent, `V5` splits the agent text into reusable contexts,
`V6` tool wording, `V7` AI Agent Lookups + the demo `demo_account` table, `V8` the four seeded lookups and their tool links).

## OpenAI configuration
```bash
export OPENAI_API_KEY=sk-...
```
Settings live in `src/main/resources/application.yaml` under `openai:` (voice, backend model and reasoning-effort dropdown
options, defaults, endpoint path).

> **Verify model ids for your account.** The OpenAI docs mention several backend Responses model ids
> (`gpt-6-luna`, `gpt-6-sol`, `gpt-5.6-terra`) and do not list the valid `reasoning.effort` values. The Agent
> Configuration screen has a **Check models** button (calls `GET /v1/models/{id}`) and the Debug panel shows any
> `responses_validation_failed` / create errors. Edit `openai.options` if your account differs.

## Run from IntelliJ IDEA
1. Open the folder as a Maven project; set **Project SDK = JDK 25** (File ▸ Project Structure).
2. Run configuration: **Spring Boot** ▸ main class `com.example.gptlivecallplayground.GptLiveCallPlaygroundApplication`.
3. In *Modify options ▸ Environment variables* add `OPENAI_API_KEY=sk-...` (and `DB_*` if needed).
4. Run (or Debug) and open <http://localhost:8080>.

Command line alternative: `./mvnw spring-boot:run`.

### Debugging tips
- Breakpoints: `DelegationEventProcessor.onFunctionCall` / `runCall` (delegation loop), `ToolExecutor.execute`,
  and `LookupExecutor.execute` (one lookup; also what the lookup screen's **Test** panel runs).
- The **Debug / Event panel** shows every event: session lifecycle, delegated `response.event → …`, tool calls with
  arguments/result/duration, and errors. `/debug` keeps the history in PostgreSQL (`session_event`, `tool_execution`); each tool call
  shows which lookup answered it (`tool_execution.lookup_id`).
- Set `logging.level.com.example.gptlivecallplayground=DEBUG` for more server logging.
- Prompt logging is ON by default via `logging.level.gptlive.prompts=DEBUG` in `application.yaml` (set it to INFO to turn it off): it prints the exact voice
  instructions, backend instructions and tool list sent to OpenAI for each new call. The full request body is also always stored in
  the Debug panel / `session_event` as `POST /v1/live/sessions`.

## The two prompts
Responses delegation uses two models, each with its own instructions:
- **GPT-Live (voice)** – `session.instructions` = the System, Customer info and FAQ sections of the picked call contexts, for the customer chosen on the Playground.
- **Backend (tool-selection) model** – `delegation.responses.instructions` = `openai.backend-instructions` from
  `application.yaml` (tool-use and spoken-answer guidance) only. It never sees the System text. Customer info and FAQ are
  *not* copied into it by default: live calls showed it still fills tool arguments (account number, current package)
  correctly, because GPT-Live supplies the conversation context. If tool calls ever come back with missing or wrong
  arguments, set `BACKEND_INCLUDE_CUSTOMER_INFO=true` and/or `BACKEND_INCLUDE_FAQ=true` (config keys
  `openai.backend-include-customer-info` / `openai.backend-include-faq`) and restart.

Both are shown in the "What the agent gets" panel.

## Using the app
The configuration has three levels, matching the mockups:

```
AI Agent Call  ──picks (in order)──▶  AI Agent Call Context  ──picks (in order)──▶  System Context
 name, voice,                          name, description,                          Customer Info Context
 tool-selection model + effort         + AI Agent Call Tools                       FAQ Context
```
1. **System Context / Customer Info Context / FAQ Context** – the building blocks. System and Customer info text may use
   `{{variable}}` chips (name, package, subscription status, expiry date, days remaining, account number), filled in for the
   customer chosen on the call. The Customer info screen previews the template for a sample customer.
2. **AI Agent Call Context** – a reusable bundle: ordered System / Customer info / FAQ sections plus the backend tools that come with them.
3. **AI Agent Call** – name, the call contexts to use (ordered), the **voice** and the **tool-selection model + reasoning effort**.
   The right panel shows what each picked context brings and the full assembled instructions. The prompt is grouped by section:
   all System sections, one "Customer info" block, one "FAQ" block (a section picked twice appears once); the agent's tools are the
   union of its contexts' tools.
4. **AI Agent Call Tools** – view/edit tool definitions: a technical name, the descriptions the agent reads, the parameters (turned
   into the stored JSON schema) and the **lookup** that answers the tool. A tool with no lookup is flagged and never exposed.
   **AI Agent Lookups** – how a tool gets its answer: *API URL (GET)* (placeholders such as `{account_number}`, request headers, outputs
   picked with JsonPath) or *SQL (SELECT on a data source)* (named binds such as `:package_name`, outputs are columns of the first
   row). `customerId` and `msisdn` inputs are filled from the call (the customer picked on the Playground), never by the model; every
   other input needs a tool parameter with the same name. A secret header is write-only (shown as `••••••`, kept when left empty).
   The **Test** panel runs the saved lookup exactly as a call would.
5. **Voice Playground** – pick the agent **and the customer on the call**, **Start call**, allow the microphone, and say e.g.
   *"Which channels come with Premium?"*, *"How much does Standard cost?"*, *"What's my balance?"*.
   Watch the Debug panel: `function_call list_package_channels` → `tool.executed` → `response.item.create` → `response.create`.

An item cannot be deleted while something uses it (the message names where it is used). Changes apply to new calls only.

Sample data: packages Basic / Standard / Premium / Sports Plus / Family; customers `ACC-100234` (paid up),
`ACC-100871` (19.99 due), `ACC-100552` (69.98 overdue). Balances and due dates live in the mock table `demo_account`
(read by the SQL lookup and by the mock billing endpoint); each customer also has a `msisdn`.

## Sharing a test session with teammates (tunnel)
Browsers only allow the microphone on HTTPS or `localhost`, so to let teammates call you from their machines, run the app
locally and expose it through an HTTPS tunnel (e.g. `ngrok http 8080` after `ngrok config add-authtoken ...`).

1. Start the app (`OPENAI_API_KEY` set), then run the tunnel in another terminal and share the printed `https://...` URL.
2. Stop the tunnel and the app when the session is over.

**There is no login by default**, so anyone who has the tunnel URL can start calls on your OpenAI key and read the Debug
history. To require a shared HTTP Basic login, start the app with `APP_AUTH_ENABLED=true` and `APP_PASSWORD=...`
(`APP_USERNAME` defaults to `demo`; with no password a random one is printed in the log).

Things to know: every call is billed to your OpenAI key; teammates share one agent configuration (edits affect
the next call for everyone); the Debug panel shows all sessions; your laptop must stay awake and online.

## Adding a tool
No Java is needed.
1. On **AI Agent Lookups**, create a lookup: an *API URL (GET)* (URL template with `{inputs}`, headers, outputs as JsonPaths) or *SQL*
   (one read-only `SELECT` with `:inputs`, outputs as column names). Use **Test** to check it.
2. On **AI Agent Call Tools**, create the tool: technical name, "what it does" / "use when", a parameter for every model input of the
   lookup, and select the lookup. Add the tool to a call context, then use that on an agent.

Start a new call to pick up changes (tools and instructions are fixed per session).

The seeded tools use these lookups: `check_account_balance` → *Account balance (billing API)* (a URL lookup against the playground's
own `/mock/billing` endpoint, bearer token `MOCK_BILLING_TOKEN`, default `demo-billing-token`; an *Account balance (SQL)* variant is
also provided), `get_package_details` → *Package details*, `list_package_channels` → *Package channels* (SQL on the `default` data
source, which is this database). To demo a timeout, add `&delay=5000` to the billing lookup's URL.

### Trying the lookups on a live call
Pick **Maria Santos** on the Playground (the app must run on port 8080, because the seeded billing lookup calls `localhost:8080`):

| Say | Lookup used | Expected |
|---|---|---|
| "What's my balance?" | Account balance (billing API) | 19.99 USD, due 19 Dec 2026 |
| "How much does Premium cost?" / "Which channels come with Premium?" | Package details / Package channels | 59.99 a month / 21 channels |
| "How much is the Gold package?" or the balance of another customer's account | the same lookups | `found:false`; the agent says it cannot find it, no invented answer |
| Switch the tool to *Account balance (SQL)*, ask the balance | Account balance (SQL) | the same 19.99 |
| Add `&delay=5000` to the billing URL, ask the balance | Account balance (billing API) | `timeout` after about 3 s; the agent apologises and offers a follow-up |

The Debug page lists each call with its lookup, result and duration. Remove `&delay=5000` afterwards.

## Tests
```bash
./mvnw test
```
Covers the lookup save rules and screens (secrets never rendered), the lookup executor (URL against the mock billing endpoint, SQL
on the local PostgreSQL including a write attempt that must fail), registry (only lookup-backed tools exposed), validation, executor error handling, the delegation
processor (single/parallel/repeated calls, deduplication, replay, errors, send failures), prompt assembly, the session body
sent to OpenAI, the HTTP endpoints, and integration tests against the local PostgreSQL (Flyway + JPA).

## Known limitations / notes
- Voice, models and instructions are immutable once a session starts (a GPT-Live restriction); change them and start a new call.
- Exact nested event names beyond those documented are logged and ignored, not assumed.
- Lookups: the save-time SQL checks (no `;`, comments, write keywords, …) are only a hint; the real guard is the read-only transaction
  plus `statement_timeout`. SQL lookups run on this same database and could still *read* any table, including `ai_agent_lookup`; secret
  header values are stored unencrypted. Fine for a local demo, not for production (which uses separate, restricted data sources).
- Only ACTION-type tools differ semantically (never re-run on duplicate); none ship in the sample set.
- Authentication is off by default; the optional login is a single shared HTTP Basic user (no users/roles), meant for a short, tunnelled team test, not production.
