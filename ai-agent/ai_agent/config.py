from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """All configuration comes from environment variables (or a local .env file).

    M0 only needs these two. Later milestones add QDRANT_URL, LLM_API_KEY, thresholds, etc.
    """

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    port: int = 8000
    kafka_bootstrap_servers: str = "localhost:9092"


settings = Settings()
