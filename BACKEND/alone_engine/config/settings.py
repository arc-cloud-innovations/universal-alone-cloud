from functools import lru_cache
from typing import Optional
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore"
    )

    # General Application Settings
    alone_env: str = "development"
    alone_debug: bool = True
    alone_host: str = "127.0.0.1"
    alone_port: int = 8443

    # Activation & Session
    alone_wake_phrase: str = "Hey Siri"
    alone_wake_phrases: list[str] = ["hey siri", "siri", "hey alone", "alone", "ok siri", "ok alone"]
    alone_sleep_phrase: str = "ALONE, go to sleep"
    alone_session_timeout_seconds: int = 60

    # AI Configuration — STONE 1.0
    ai_provider: str = "stone"
    ai_api_key: Optional[str] = None
    ai_model_name: Optional[str] = "Stone-1.0"

    # Voice / Audio Configuration
    stt_provider: str = "mock"  # "mock", "whisper", "local"
    stt_api_key: Optional[str] = None
    tts_provider: str = "macos_say"  # "macos_say", "mock", "elevenlabs"
    tts_api_key: Optional[str] = None

    # Wake Word Configuration
    wake_provider: str = "mock"  # "mock", "porcupine", "openwakeword"
    wake_access_key: Optional[str] = None

    # Storage
    alone_db_path: str = "alone.db"


@lru_cache()
def get_settings() -> Settings:
    return Settings()
