# Event schemas

The machine-readable form of `docs/EVENTS.md`: one JSON Schema (draft 2020-12) file per event and version.
They are the contract between services (golden rule 5). Change an event in `docs/EVENTS.md` and here together.

| File | Describes |
|---|---|
| `envelope.v1.json` | The wrapper every event has (`event_id`, `event_type`, `event_version`, `occurred_at`, `tenant_id`, `correlation_id`, `payload`). The `payload` is any object; the event schemas below pin it down. |
| `ticket.created.v1.json` | Ticket Service -> AI Agent. Includes the tenant's active categories (always containing `Other`). |
| `notification.send.v1.json` | Ticket Service -> Notification Service. |
| `ticket.analyzed.v1.json` | AI Agent -> Ticket Service. **Added with M4**, when the AI Agent starts producing it. |

## Rules
- Each event schema describes the **complete message** (envelope fields and payload), so a consumer validates
  one file. It repeats the envelope fields; `EventContractTest` checks that every event also satisfies
  `envelope.v1.json`.
- File name = `<event_type>.v<event_version>.json`. The schema pins `event_type` and `event_version` with
  `const`, and a test checks that the file name agrees.
- Producers validate in tests before publishing; consumers validate on receipt.
- **Consumers must ignore unknown fields**, so the schemas do not forbid extra properties. A change that
  removes or renames a field, or changes its meaning, is breaking: add a new `*.v2.json` and a new
  `event_version`; do not edit v1.
- `format` keywords (`uuid`, `date-time`) are backed by a `pattern`, so they are enforced even by a validator
  that treats `format` as a hint.
- `email` has only a permissive `pattern` (`something@domain.tld`), no `format: email`: a strict email
  validator rejects addresses that Supabase accepts (for example `.test` domains), and the contract must not
  be stricter than where the address came from.
- Nullable by design: `customer_first_name` / `first_name` (profiles.first_name is optional) and a category's
  `description`. A nullable field is still **required**: it must be present, with the value `null`.

## Validating
- Java (Ticket Service): `ticket-service/src/test/java/.../events/EventContractTest.java` (networknt
  `json-schema-validator`, format assertions on).
- Python (AI Agent, from M4): `jsonschema` with `FormatChecker`, loading these same files.
