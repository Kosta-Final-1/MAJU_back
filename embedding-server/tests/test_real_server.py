import math

from fastapi.testclient import TestClient

from app.main import app

# 실제 Ollama 서버(.env의 OLLAMA_BASE_URL)에 요청을 보내는 테스트다. embedding-server 폴더에서 실행한다.
URL = "/api/internal/v1/embeddings"
REQUEST_ID = "11111111-1111-4111-8111-111111111111"
DIMENSIONS = 1024

client = TestClient(app)


def body(input_type: str, items: list[dict]) -> dict:
    """요청 본문을 만든다."""
    return {"contractVersion": 1, "requestId": REQUEST_ID, "inputType": input_type, "items": items}


def item(input_id: str, text: str) -> dict:
    """요청 items의 한 줄을 만든다."""
    return {"inputId": input_id, "text": text}


def norm(vector: list[float]) -> float:
    """벡터 길이를 구한다."""
    return math.sqrt(sum(value * value for value in vector))


def cosine(left: list[float], right: list[float]) -> float:
    """두 벡터가 얼마나 비슷한지 구한다(1에 가까울수록 비슷함)."""
    return sum(a * b for a, b in zip(left, right, strict=True)) / (norm(left) * norm(right))


def test_query_returns_one_normalized_1024_vector():
    """질문 1개를 보내면 길이 1인 1024차원 벡터 하나를 받는다."""
    response = client.post(URL, json=body("QUERY", [item("q", "바다에서 본 노을 기억나?")]))

    assert response.status_code == 200
    data = response.json()
    assert data["requestId"] == REQUEST_ID
    assert data["dimensions"] == DIMENSIONS
    assert len(data["items"]) == 1
    embedding = data["items"][0]["embedding"]
    assert len(embedding) == DIMENSIONS
    assert all(math.isfinite(value) for value in embedding)
    assert math.isclose(norm(embedding), 1.0, abs_tol=1e-3)


def test_document_keeps_input_order():
    """여러 문장을 보내면 같은 순서의 inputId로 벡터를 돌려받는다."""
    items = [item("chunk-a", "USER: 오늘 바다 갔어\nPERSONA: 노을 예뻤어?"), item("chunk-b", "USER: 점심 뭐 먹지")]

    response = client.post(URL, json=body("DOCUMENT", items))

    assert response.status_code == 200
    assert [entry["inputId"] for entry in response.json()["items"]] == ["chunk-a", "chunk-b"]


def test_similar_texts_are_closer_than_unrelated_text():
    """뜻이 비슷한 문장끼리가 관계없는 문장보다 더 비슷한 벡터를 가진다."""
    items = [
        item("sea-1", "바닷가에서 해 지는 걸 같이 봤지"),
        item("sea-2", "해변에서 노을을 함께 본 기억"),
        item("tax", "부가가치세 신고 기한은 언제인가요"),
    ]

    response = client.post(URL, json=body("DOCUMENT", items))

    assert response.status_code == 200
    sea_1, sea_2, tax = (entry["embedding"] for entry in response.json()["items"])
    assert cosine(sea_1, sea_2) > cosine(sea_1, tax)


def test_too_long_text_is_rejected_not_truncated():
    """모델 한도(8192토큰)를 넘는 글은 몰래 자르지 않고 422로 거부한다."""
    long_text = "가나다라마바사 아자차카타파하 " * 5000

    response = client.post(URL, json=body("QUERY", [item("long", long_text)]))

    assert response.status_code == 422
    assert response.json()["code"] == "EMBEDDING_INPUT_TOO_LONG"


def test_text_over_default_batch_size_is_accepted():
    """Ollama 기본 num_batch(약 2048토큰)를 넘지만 문맥 길이 8192 안인 입력도 받는다. 영문 4000자는 약 2200토큰이다."""
    text = ("memory of the trip to the sea at sunrise " * 100)[:4000]

    response = client.post(URL, json=body("DOCUMENT", [item("en", text)]))

    assert response.status_code == 200


def test_invalid_request_is_rejected_with_400():
    """모르는 필드가 있으면 Ollama를 부르기 전에 400 INVALID_REQUEST로 거부한다."""
    request_body = body("QUERY", [item("q", "안녕")])
    request_body["unknownField"] = "x"

    response = client.post(URL, json=request_body)

    assert response.status_code == 400
    assert response.json()["code"] == "INVALID_REQUEST"
