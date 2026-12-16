from enum import StrEnum
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, field_validator, model_validator
from pydantic.alias_generators import to_camel

MAX_DOCUMENT_ITEMS = 32

class CamelModel(BaseModel):
    """JSON은 camelCase, 파이썬 코드는 snake_case로 쓰게 하고 모르는 필드는 거부한다."""

    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="forbid")

class InputType(StrEnum):
    """입력 종류: 저장할 대화 묶음(DOCUMENT) 또는 검색 질문(QUERY)."""

    DOCUMENT = "DOCUMENT"
    QUERY = "QUERY"

class EmbeddingItemRequest(CamelModel):
    """임베딩할 텍스트 한 개와 그 상관 ID."""

    input_id: str = Field(min_length=1)
    text: str = Field(min_length=1)

    @field_validator("text")
    @classmethod
    def reject_blank_text(cls, value: str) -> str:
        """공백만 있는 텍스트를 거부한다. 원문은 바꾸지 않는다."""
        if not value.strip():
            raise ValueError("text는 공백만으로 이루어질 수 없습니다.")
        return value

class EmbeddingRequest(CamelModel):
    """P-01 임베딩 생성 요청 본문."""

    contract_version: int
    request_id: UUID
    input_type: InputType
    items: list[EmbeddingItemRequest]

    @model_validator(mode="after")
    def check_items(self) -> "EmbeddingRequest":
        """입력 종류별 개수와 inputId 중복을 검사한다."""
        count = len(self.items)
        if self.input_type is InputType.QUERY and count != 1:
            raise ValueError("QUERY는 items가 1개여야 합니다.")
        if self.input_type is InputType.DOCUMENT and not 1 <= count <= MAX_DOCUMENT_ITEMS:
            raise ValueError("DOCUMENT는 items가 1~32개여야 합니다.")
        input_ids = [item.input_id for item in self.items]
        if len(set(input_ids)) != len(input_ids):
            raise ValueError("inputId는 배치 안에서 고유해야 합니다.")
        return self

class EmbeddingItemResponse(CamelModel):
    """inputId와 그 텍스트의 벡터."""

    input_id: str
    embedding: list[float]


class EmbeddingResponse(CamelModel):
    """P-01 임베딩 생성 응답 본문."""

    contract_version: int
    request_id: str
    model_version: str
    dimensions: int
    items: list[EmbeddingItemResponse]