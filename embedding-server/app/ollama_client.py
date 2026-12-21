import httpx

from app.config import Settings
from app.errors import EmbeddingException, ErrorCode


class OllamaClient:
    """Ollama /api/embed를 호출해 벡터 목록을 받는다."""

    def __init__(self, settings: Settings) -> None:
        """접속 주소·모델·시간 제한 설정을 받는다."""
        self._settings = settings

    async def embed(self, texts: list[str]) -> list:
        """여러 텍스트를 한 번에 보내고 같은 순서의 벡터 목록을 돌려받는다."""
        body = {
            "model": self._settings.ollama_model,
            "input": texts,
            # 한도를 넘는 입력을 조용히 자르지 않고 오류로 받는다.
            "truncate": False,
            # num_batch도 맞춰야 실제 한도가 문맥 길이가 된다. 기본값(약 2048토큰)이면 그보다 긴 입력을 거부한다(2026-12-17 확인).
            "options": {
                "num_ctx": self._settings.ollama_context_length,
                "num_batch": self._settings.ollama_context_length,
            },
        }

        try:
            async with httpx.AsyncClient(
                    base_url=self._settings.ollama_base_url,
                    timeout=self._settings.ollama_timeout_seconds,
            ) as client:
                response = await client.post("/api/embed", json=body)
        except httpx.TimeoutException as e:
            raise EmbeddingException(ErrorCode.EMBEDDING_TIMEOUT) from e
        except httpx.HTTPError as e:
            raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR) from e

        # truncate=False일 때 한도 초과는 Ollama 버전에 따라 400 또는 413으로 온다(0.40.22는 413, 2026-12-17 확인).
        if response.status_code in (400, 413):
            raise EmbeddingException(ErrorCode.EMBEDDING_INPUT_TOO_LONG)
        if response.is_error:
            raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR)

        try:
            return response.json()["embeddings"]
        except (ValueError, KeyError, TypeError) as e:
            raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR) from e