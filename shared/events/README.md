# Event schemas

One JSON Schema file per event and version: `envelope.v1.json`, `ticket.created.v1.json`,
`ticket.analyzed.v1.json`, `notification.send.v1.json`. They are the machine-readable form
of `docs/EVENTS.md`. Producers validate in tests before publishing; consumers validate on
receipt.
