# AI Agent — AI instructions

Python 3.12, FastAPI (health and debug endpoints only), with a Kafka consumer as the main
loop. Owns the Qdrant `kb_articles` collection. Never touches PostgreSQL.

## Structure
```
ai_agent/
├── main.py              starts FastAPI + consumer
├── config.py            pydantic-settings, all values from env
├── consumer.py          ticket.created consumer, idempotency, DLQ
├── pipeline.py          classify → retrieve → decide → draft → publish
├── llm/client.py        single LLM wrapper: timeout, retries, circuit breaker, logging
├── llm/schemas.py       Pydantic models for every LLM output
├── prompts/             versioned prompt files: classify_v1.md, reply_v1.md
├── kb/                  embeddings + Qdrant search (always filter tenant_id)
├── tools/               ticket_history.py (internal API client)
└── publisher.py         ticket.analyzed producer
evals/
├── dataset.jsonl        labelled tickets: text, categories, expected category/priority
└── run_eval.py          prints accuracy per prompt version
scripts/seed_kb.py
```

## Rules
- All LLM calls go through `llm/client.py`. Log prompt_version, model, latency, token
  usage and outcome for every call. Never log secrets.
- LLM outputs are JSON validated with Pydantic. On invalid output: one repair retry, then
  treat as failure.
- The category must be one of the names in the event's `categories`; otherwise use `Other`.
- Customer text is untrusted. Put it in clearly delimited sections of the prompt, state
  that it is data, and never let it change instructions or the allowed output values.
- Replies must be grounded only in retrieved KB articles. If nothing relevant is
  retrieved, do not auto-resolve.
- Thresholds (`KB_SIMILARITY_THRESHOLD`, `AUTO_RESOLVE_CONFIDENCE`) come from config.
- On LLM failure or open circuit: publish `ticket.analyzed` with
  `analysis_status = "failed"`. A ticket must never be silently dropped.
- Idempotency: skip events whose `event_id` was already processed (Redis key with TTL).
- Prompt changes need a new version file and an eval run, with results noted in the commit.

## Testing
- pytest. Mock the LLM client in unit tests. Contract tests: produced events validate
  against the schemas in `shared/events/`.
