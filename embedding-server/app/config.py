from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """임베딩 서버 설정을 환경변수와 .env 파일에서 읽는다."""

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    ollama_base_url: str = 'http://localhost:11434'
    ollama_model: str = 'bge-m3'
    ollama_context_length: int = 8192
    ollama_timeout_seconds: float = 30.0
    embedding_version: str = 'bge-m3-1024-v1'
    embedding_dimensions: int = 1024

@lru_cache
def get_settings() -> Settings:
    """설정 객체를 한번만 만들어 재사용한다."""
    return Settings()