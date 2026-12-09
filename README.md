# AML Transaction Monitoring Platform

[![CI](https://github.com/deepak-oct/aml-monitoring-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/deepak-oct/aml-monitoring-platform/actions/workflows/ci.yml)

An event-driven backend that watches payment transactions for suspicious patterns, raises alerts,
and uses a language model to help an analyst understand each alert. A human always decides.

**Java 17 · Spring Boot 3 · Kafka · PostgreSQL · Flyway · Micrometer / Prometheus / Grafana · Ollama or Anthropic API**

> **All data is synthetic.** The rules, thresholds and country list are illustrative and are not
> compliance advice. This is a portfolio project, not a production AML system.

## Architecture

```mermaid
flowchart LR
    gen["Synthetic transaction<br/>generator (REST)"]
    kafka[("Kafka<br/>transactions<br/>3 partitions")]
    dlt[("Kafka<br/>transactions.DLT")]
    proc["Stream processor<br/>store + run rules<br/>one DB transaction"]
    pg[("PostgreSQL<br/>transactions, alerts,<br/>customers, audit_log,<br/>ai_call_log")]
    batch["Nightly batch<br/>structuring back-fill<br/>+ risk scoring"]
    api["REST API"]
    ai["AI explanation service<br/>PII masking + output guard"]
    llm{{"LLM provider<br/>Ollama (local) or<br/>Anthropic API"}}
    analyst(["Analyst"])
    prom["Prometheus"]
    graf["Grafana"]

    gen -->|"events, key = account"| kafka
    kafka -->|"3 consumer threads"| proc
    proc -->|"after 3 retries"| dlt
    proc --> pg
    batch --> pg
    analyst -->|"list alerts, explain"| api
    api --> pg
    api --> ai
    ai --> llm
    ai -->|"DRAFT + call log"| pg
    analyst -->|"approve / reject"| api
    proc -.->|"metrics"| prom
    prom -.-> graf
```

**How a transaction flows**

1. A generator publishes synthetic transactions to Kafka. The message key is the account, so all events of one account stay in order on one partition.
2. Three consumer threads store each transaction and run the rules in **one database transaction**. A failure rolls everything back and Kafka redelivers. Duplicates are ignored, so delivery is at-least-once but the result is effectively once.
3. A message that still fails after 3 retries goes to a dead-letter topic, so one bad message never blocks the stream.
4. A **nightly batch** re-scans recent history and raises structuring alerts the live rule could not raise yet (the first transfers of a pattern), then recomputes customer risk scores. It is safe to run twice and takes a PostgreSQL advisory lock so only one instance runs.
5. An analyst can ask for an **AI explanation** of an alert. The model writes a draft only. A human approves or rejects it.

## Detection rules

| Rule | Fires when | Severity |
|---|---|---|
| `STRUCTURING` | 5 or more transfers between 9,000 and 10,000 on one account and direction within 24 hours | HIGH |
| `RAPID_MOVEMENT` | An outgoing payment of 10,000 or more closely matches an incoming one from the last 30 minutes | HIGH |
| `HIGH_RISK_COUNTRY` | The counterparty country is on a configurable list | MEDIUM |
| `LARGE_AMOUNT` | A single transaction of 50,000 or more | MEDIUM |

Rules are small classes behind one `Rule` interface, and every threshold is configurable in `application.yml`.

## AI explanations and guardrails

```mermaid
sequenceDiagram
    actor A as Analyst
    participant API as REST API
    participant S as Explanation service
    participant G as Guards
    participant M as LLM (Ollama / Anthropic)
    participant DB as PostgreSQL

    A->>API: POST /api/alerts/{id}/explain
    API->>S: explain(alert)
    S->>DB: load alert facts (no customer name)
    S->>S: build prompt, mask account number, scrub PII
    S->>M: system prompt + facts + typology note
    M-->>S: draft text
    S->>G: check output (leaks, accusations, decisions, unknown numbers)
    alt blocked
        S->>DB: log call as BLOCKED, save nothing
        S-->>A: status BLOCKED + reasons
    else allowed
        S->>DB: save DRAFT + log call + audit entry
        S-->>A: status DRAFT
        A->>API: review APPROVED or REJECTED
        API->>DB: update status + audit entry
    end
```

| Risk | Control |
|---|---|
| Personal data sent to a model | The prompt is built from structured facts only: no customer names, and the account number is masked (`SE****1234`). A second pass removes account numbers, e-mail addresses and phone numbers. |
| Prompt injection through data fields | Values are sanitised, placed inside data tags, and the model is told to treat them as data. |
| The model decides or accuses | The system prompt forbids it and an output guard blocks accusations and "freeze / block / close" advice. A human approves every explanation (`DRAFT` to `APPROVED` or `REJECTED`). |
| The model invents facts | Numbers in the answer are compared with the alert facts, and unknown numbers produce a warning that is stored. The system prompt says the typology notes are background, not facts about the alert. |
| No record of what the AI did | Every call is stored in `ai_call_log` (masked prompt, response, status, guard findings, latency), and generation and review also write to `audit_log`. |
| Slow or unavailable model | The AI service is outside the Kafka path, so alerts are never delayed. |

The provider is a setting (`aml.ai.provider`): `ollama` runs a local model with no API key and no data leaving the machine, and `anthropic` calls the hosted API. See [docs/ai-design.md](docs/ai-design.md).

## Quick start

**Needs:** JDK 17, Maven, Docker. Optional: [Ollama](https://ollama.com) for the AI explanations.

```bash
docker compose up -d                    # PostgreSQL and Kafka
mvn spring-boot:run                     # the application, on http://localhost:8080
```

Generate synthetic traffic and look at the alerts (on Windows PowerShell use `curl.exe`):

```bash
curl -X POST "http://localhost:8080/api/generator/run?events=500&seed=7"
curl "http://localhost:8080/api/alerts?limit=5"
curl -X POST "http://localhost:8080/api/batch/run"          # nightly job, on demand
curl "http://localhost:8080/api/customers/risk?limit=5"
```

AI explanation (needs Ollama with `ollama pull llama3.2:3b`, or an `ANTHROPIC_API_KEY`):

```bash
curl -X POST "http://localhost:8080/api/alerts/<alert-id>/explain"
curl -X POST "http://localhost:8080/api/alerts/<alert-id>/explanation/review?decision=APPROVED"
```

Optional monitoring (Prometheus on :9090, Grafana on :3000, login `admin` / `admin`, local use only):

```bash
docker compose --profile monitoring up -d
```

## API

| Method and path | Purpose |
|---|---|
| `POST /api/generator/run?events=&seed=` | Publish synthetic transactions (same seed gives the same data) |
| `GET /api/alerts?status=&limit=` | List alerts with their evidence |
| `POST /api/alerts/{id}/explain?force=` | Create or fetch the AI draft explanation |
| `POST /api/alerts/{id}/explanation/review?decision=` | Approve or reject a draft |
| `POST /api/ai/evaluate?perRule=` | Smoke test of the AI layer on labelled alerts |
| `GET /api/ai/status` | Which provider and model are active |
| `POST /api/batch/run`, `GET /api/batch/runs` | Run the nightly job, and see its history |
| `GET /api/customers/risk` | Highest customer risk scores |
| `GET /api/stats` | Row counts |
| `GET /actuator/prometheus` | Metrics |

## Measured results

Everything below was measured on one Windows laptop with 7.7 GB of RAM, with PostgreSQL and Kafka in Docker Desktop and the application started with Maven. Treat the numbers as indicative of this setup, not as a benchmark.

**Detection against the generator's labels** (500 events, seed 7: 444 normal, 32 structuring, 16 rapid movement, 6 high-risk country, 2 volume spike)

| Injected scenario | Alert raised | Count |
|---|---|---|
| High-risk country | `HIGH_RISK_COUNTRY` | 6 of 6 |
| Rapid movement (8 pairs) | `RAPID_MOVEMENT` | 8 of 8 pairs |
| Volume spike | `LARGE_AMOUNT` | 2 of 2 |
| Structuring | `STRUCTURING` from the live rule | 16 of 32 transactions |
| Structuring | extra `STRUCTURING` alerts from the nightly batch | 16 more |

The live rule needs 5 transfers in the window, so the first transfers of each pattern pass unflagged. The nightly batch closes that gap. Rapid-movement payments of 50,000 or more also raised `LARGE_AMOUNT` (14 alerts), which is correct behaviour.

**Nightly batch:** the first run created 16 alerts and updated 16 customer scores in 146 ms.

**AI explanation:** `llama3.2:3b` through Ollama returned a valid draft in about 25 s on its first call (likely including model load time; not yet repeated with a warm model).

**Throughput** (`scripts/load-test.ps1`, single run of 50,000 events on a laptop with 7.7 GB RAM, 3 partitions, consumer concurrency 3; no events lost, 0 dead letters)

| Metric | Result |
|---|---|
| End-to-end rate (sent to stored in PostgreSQL) | 530 events/s (50,000 events in 94.4 s) |
| p95 per-event processing time (Prometheus histogram, read from Grafana) | about 3 to 4 ms |

The generator produces about 26,000 events/s, so Kafka absorbs the burst and the consumer lag peaks near 16,000 records before draining. Processing time covers the work inside the handler only, not Kafka polling or commit. Peak throughput on the dashboard was higher than the average, and it was lower on a table that already held 52,000 rows; the cause is not yet measured.

How to repeat the measurements: [docs/observability.md](docs/observability.md).

## Design decisions and trade-offs

- **Idempotent writes over exactly-once Kafka.** Unique constraints make reprocessing safe, which is simpler than Kafka transactions and enough for this use.
- **One database transaction for the transaction and its alerts.** Either everything is saved or nothing is, and Kafka retries.
- **Batch scoring recomputes from data instead of incrementing.** Running it twice gives the same result.
- **Advisory lock instead of a scheduler framework.** Enough to stop two instances running the job at once.
- **A partial index for the structuring scan.** It covers only the narrow amount band, so it stays small as the table grows. [docs/performance-measurement.md](docs/performance-measurement.md) shows how to measure the effect with `EXPLAIN ANALYZE`.
- **The AI is outside the streaming path and can only draft.** A slow or wrong model cannot delay alerts or change a decision.
- **Plain REST clients for the model providers** rather than a framework, so providers are easy to swap.

## Limitations

- Synthetic data only. The rules and thresholds are illustrative and are far simpler than a real transaction-monitoring system.
- The structuring scenario makes up a large share of the synthetic traffic, much more than in real life.
- A single Kafka broker, no replication, no TLS or authentication, and PostgreSQL on the same machine.
- **The REST API has no authentication.** It is meant for local use. Adding it would be the first step towards deployment.
- The typology notes are found by rule code, which is simple retrieval and not vector search. They are generic background, not legal guidance.
- A small local model sometimes ignores the requested format or over-states things, which is why the guards and the human review exist. `POST /api/ai/evaluate` is a smoke test (guard pass rate, keyword presence, latency), not a quality benchmark.

## Roadmap

- [x] Synthetic generator and Kafka producer
- [x] Consumer, rules engine, alerts, dead-letter topic
- [x] Nightly structuring back-fill and customer risk scoring
- [x] AI alert explanations with guardrails and audit
- [x] Metrics, Prometheus and Grafana, load test, Dockerfile, CI
- [ ] Terraform for Azure and a deploy job
- [ ] Authentication for the API
- [ ] A small analyst UI
- [ ] Embedding-based retrieval (pgvector) for the typology notes

## Project layout

```
src/main/java/com/deepak/aml/
  api/          REST controllers
  domain/       transaction event and scenario labels
  generator/    synthetic accounts and transactions
  messaging/    Kafka producer, topics, error handling
  processing/   consumer and transaction processor
  rules/        the four detection rules
  persistence/  JDBC repositories
  batch/        nightly job: back-fill and risk scoring
  ai/           provider clients, masking, guards, explanation service
src/main/resources/db/migration/   Flyway migrations V1 to V4
monitoring/     Prometheus config and Grafana dashboard
scripts/        load test
docs/           design notes
```

Tests: unit tests for the rules, generator, masking, prompt builder, output guard and explanation service, and Testcontainers integration tests for the Kafka-to-alert pipeline and the nightly batch.
