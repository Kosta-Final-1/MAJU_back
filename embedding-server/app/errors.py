from enum import Enum

from fastapi.responses import JSONResponse

class ErrorCode(Enum):
    """내부 API 오류 코드와 HTTP 상태, 메시지, 재시도 가능 여부"""

    INVALID_REQUEST = (400, "입력값을 확인해주세요.", False)
    UNSUPPORTED_CONTRACT_VERSION = (400, "지원하지 않는 계약 버전입니다.", False)
    EMBEDDING_INPUT_TOO_LONG = (422, "입력이 모델 한도를 넘었습니다.", False)
    EMBEDDING_PROVIDER_ERROR = (502, "임베딩 공급자 처리에 실패했습니다.", True)
    EMBEDDING_TIMEOUT = (504, "임베딩 응답 시간이 초과되었습니다.", True)

    def __init__(self, status_code: int, message: str, retryable: bool) -> None:
        """튜플 값을 이름 있는 속성으로 풀어둔다."""
        self.status_code = status_code
        self.message = message
        self.retryable = retryable

class EmbeddingException(Exception):
    """오류 코드를 담아 공통 오류 응답으로 바꿀 예외."""

    def __init__(self, error_code: ErrorCode) -> None:
        """어떤 오류인지 코드를 받아 저장한다."""
        super().__init__(error_code.message)
        self.error_code = error_code

def to_error_response(error_code: ErrorCode) -> JSONResponse:
    """오류 코드를 공통 내부 오류 JSON으로 바꾼다."""
    return JSONResponse(
        status_code=error_code.status_code,
        content={
            "code": error_code.name,
            "message": error_code.message,
            "retryable": error_code.retryable,
            "details": {}
        }
    )