# AI alert explanations: design notes

An analyst can ask for a plain-language explanation of why an alert was raised
(`POST /api/alerts/{id}/explain`). The model only explains. It never decides.

## Providers
`aml.ai.provider` selects the model behind one `LlmClient` interface:
- `ollama` (default): a local model, free, no data leaves the machine.
- `anthropic`: a hosted model, needs the `ANTHROPIC_API_KEY` environment variable.

## Guardrails
| Risk | Control |
|---|---|
| Personal data sent to a model | Prompt is built from structured facts only. No customer names. Account number masked (`SE****1234`). A second regex pass (`PiiMasker.scrub`) removes account numbers, e-mail and phone numbers from the whole prompt. |
| Prompt injection through data fields | Values are sanitised (control characters and `<`/`>` removed, length capped), placed inside `<alert_facts>` tags, and the system prompt says to treat them as data. |
| Model makes or suggests a decision | System prompt forbids it, and `OutputGuard` blocks accusations and recommendations to close, block or freeze. A human approves or rejects every explanation (`DRAFT` -> `APPROVED` / `REJECTED`). |
| Model invents facts | Numbers in the answer are compared with the numbers in the prompt. Unknown numbers produce a warning that is stored with the call. |
| Model leaks data in its answer | `OutputGuard` blocks answers that contain account numbers, e-mail or phone numbers. |
| Slow or unavailable model | The explanation service is outside the Kafka path, so alerts are never delayed. Failures are logged as `FAILED`. |
| No record of what the AI did | Every call is stored in `ai_call_log` (masked prompt, response, status, guard findings, latency). Generation and review also write to `audit_log`. |

## What it is not
- The typology notes are retrieved by rule code, not by embedding similarity. It is "grounded
  prompting", not vector RAG. The `TypologyRetriever` can be replaced by a pgvector retriever later.
- The notes are generic background written for this demo, not legal or compliance guidance.
- `POST /api/ai/evaluate` is a smoke test (guard pass rate, keyword presence, latency), not a
  quality benchmark.
- The country list and thresholds are illustrative.

## Words you can use on a CV (only after you have run it)
"Built LLM-assisted alert triage with a provider-agnostic client (local Ollama and hosted API),
PII masking, output guardrails, human approval and a full audit trail of every model call."
