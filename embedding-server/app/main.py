import logging
from time import monotonic
from typing import Annotated

from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.config import Settings, get_settings
from app.errors import EmbeddingException, ErrorCode, to_error_response
from app.ollama_client import OllamaClient
from app.schemas import EmbeddingRequest, EmbeddingResponse
from app.service import EmbeddingService

app = FastAPI(title="MAJU Embedding Server")


def get_embedding_service(settings: Annotated[Settings, Depends(get_settings)]) -> EmbeddingService:
    """설정을 넣은 임베딩 서비스를 만들어 경로 함수에 넘긴다."""
    return EmbeddingService(settings, OllamaClient(settings))


@app.post("/api/internal/v1/embeddings", response_model=EmbeddingResponse)
async def create_embeddings(
        body: EmbeddingRequest,
        service: Annotated[EmbeddingService, Depends(get_embedding_service)],
) -> EmbeddingResponse:
    """P-01: 텍스트 목록을 받아 벡터 목록을 돌려준다."""
    start = monotonic()
    outcome = "failed"
    try:
        response = await service.create_embeddings(body)
        outcome = "completed"
        return response
    finally:
        logging.getLogger("uvicorn.error").info(
            "embedding requestId=%s outcome=%s duration=%dms",
            body.request_id, outcome, (monotonic() - start) * 1000,
        )


@app.exception_handler(EmbeddingException)
async def handle_embedding_exception(request: Request, exc: EmbeddingException) -> JSONResponse:
    """서비스에서 던진 오류를 공통 내부 오류 형식으로 바꾼다."""
    return to_error_response(exc.error_code)


@app.exception_handler(RequestValidationError)
async def handle_validation_error(request: Request, exc: RequestValidationError) -> JSONResponse:
    """FastAPI 기본 422 대신 400 INVALID_REQUEST로 바꾼다(모르는 필드·잘못된 JSON 포함)."""
    return to_error_response(ErrorCode.INVALID_REQUEST)
