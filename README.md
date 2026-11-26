# AML Transaction Monitoring Platform

Event-driven transaction monitoring with AI-assisted alert triage.
Built with Java 21, Spring Boot, Kafka and PostgreSQL.

> **Status:** early development. All data is synthetic.

## Goals
- Ingest payment transactions through Kafka
- Detect suspicious patterns with configurable rules (structuring, rapid movement, high-risk countries)
- Run nightly batch jobs for customer risk scoring
- Use an LLM to explain alerts and draft case summaries (human stays in control, every prompt audited)

## Architecture (target)
```
Generator -> Kafka -> Rules engine -> PostgreSQL (alerts)
                                   -> Nightly batch (risk scores)
                                   -> AI service (explain / summarise)
                                   -> REST API -> Grafana
```

## Run locally
```bash
docker compose up -d        # PostgreSQL + Kafka
mvn spring-boot:run
```
Health check: http://localhost:8080/actuator/health

## Roadmap
- [x] Project scaffold, DB schema, CI
- [ ] Transaction generator with injected suspicious patterns
- [ ] Kafka producer/consumer with dead-letter topic
- [ ] Rules engine
- [ ] Nightly risk-scoring job
- [ ] AI alert explanation (RAG)
- [ ] Terraform for Azure, Grafana dashboards
