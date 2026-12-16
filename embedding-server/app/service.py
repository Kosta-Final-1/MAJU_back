import math

from app.config import Settings
from app.errors import EmbeddingException, ErrorCode
from app.ollama_client import OllamaClient
from app.schemas import EmbeddingItemResponse, EmbeddingRequest, EmbeddingResponse

SUPPORTED_CONTRACT_VERSION = 1


class EmbeddingService:
    """요청 텍스트를 임베딩하고 결과가 계약에 맞는지 검증한다."""

    def __init__(self, settings: Settings, client: OllamaClient) -> None:
        """설정과 Ollama 클라이언트를 받는다."""
        self._settings = settings
        self._client = client

    async def create_embeddings(self, request: EmbeddingRequest) -> EmbeddingResponse:
        """계약 버전을 확인하고 임베딩한 뒤 inputId와 벡터를 짝지어 돌려준다."""
        if request.contract_version != SUPPORTED_CONTRACT_VERSION:
            raise EmbeddingException(ErrorCode.UNSUPPORTED_CONTRACT_VERSION)

        texts = [item.text for item in request.items]
        embeddings = await self._client.embed(texts)
        self._validate(embeddings, len(texts))

        return EmbeddingResponse(
            contract_version=SUPPORTED_CONTRACT_VERSION,
            request_id=str(request.request_id),
            model_version=self._settings.embedding_version,
            dimensions=self._settings.embedding_dimensions,
            items=[
                EmbeddingItemResponse(input_id=item.input_id, embedding=vector)
                for item, vector in zip(request.items, embeddings, strict=True)
            ],
        )

    def _validate(self, embeddings: list, expected_count: int) -> None:
        """개수·차원·유한 수를 검사해 부분 실패를 성공처럼 돌려주지 않는다."""
        if not isinstance(embeddings, list) or len(embeddings) != expected_count:
            raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR)
        for vector in embeddings:
            if not isinstance(vector, list) or len(vector) != self._settings.embedding_dimensions:
                raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR)
            if not all(_is_finite_number(value) for value in vector):
                raise EmbeddingException(ErrorCode.EMBEDDING_PROVIDER_ERROR)


def _is_finite_number(value: object) -> bool:
    """NaN·무한대·숫자가 아닌 값을 걸러낸다(True/False도 숫자로 치지 않는다)."""
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)