from fastapi import FastAPI

# M0: FastAPI only. The Kafka consumer is added in M4.
app = FastAPI(title="ai-agent")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}
