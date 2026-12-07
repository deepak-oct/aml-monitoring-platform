# Observability and load testing

## What is measured (Micrometer -> Prometheus -> Grafana)

| Metric (Prometheus name) | Meaning |
|---|---|
| `aml_transactions_processed_total{result}` | stored / duplicate / failed transactions |
| `aml_transaction_processing_seconds_*` | time to store one transaction and run all rules (histogram, gives p50/p95/p99) |
| `aml_alerts_raised_total{rule,source}` | alerts by rule and by origin (stream or nightly batch) |
| `aml_kafka_dead_letters_total` | messages that failed all retries |
| `aml_ai_calls_total{provider,status}` | model calls: OK, BLOCKED by the guard, FAILED |
| `aml_ai_latency_seconds_*` | model latency per provider and outcome |
| `aml_batch_duration_seconds_*`, `aml_batch_runs_total{status}` | nightly batch |
| `jvm_*`, `kafka_consumer_*` | provided automatically (heap, consumer lag) |

> Note: the alert counter is called `aml.alerts.raised`, not `...created`. The Prometheus Java
> client reserves the `_created` suffix and silently strips it, which hid the metric.

## Start the monitoring stack (optional, about 500 MB of RAM)
```powershell
docker compose --profile monitoring up -d
```
- Prometheus: http://localhost:9090  (check Status -> Targets: the app must be `UP`)
- Grafana: http://localhost:3000  (user `admin`, password `admin`, local use only)
  The dashboard "AML Monitoring Platform" is loaded automatically.

## Measuring throughput honestly
1. Close Ollama, browsers and anything else heavy. Keep the same machine for every run.
2. Start Docker, the app, and the monitoring stack.
3. Run `.\scripts\load-test.ps1 -Events 50000` at least three times.
4. Write down for each run: end-to-end events/s, and p95 latency from the Grafana panel.
5. Quote the **median** of the runs, with the hardware, for example:
   "about N events/s end to end on a laptop with 8 GB RAM (PostgreSQL and Kafka in Docker)".

Things that make the number smaller than a real system would show, so state them:
single Kafka broker, one consumer group with 3 threads, PostgreSQL in a container on the same laptop.
Things that make it larger: synthetic, small rows, no network between the parts.

## Limits of these measurements
- The processing timer covers the work inside the processing method, not the final commit.
- A message that is retried is counted once per attempt.
- The consumer-lag panel depends on Kafka client metrics being bound by Spring Boot. If it is empty, ignore it.
