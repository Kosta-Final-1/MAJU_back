import asyncio
import logging
from unittest.mock import AsyncMock
from uuid import uuid4

import pytest

from app.main import create_embeddings
from app.schemas import EmbeddingRequest


@pytest.mark.parametrize("failed", [False, True])
def test_request_id_without_text(caplog, failed):
    body = EmbeddingRequest(contractVersion=1, requestId=uuid4(), inputType="QUERY",
                            items=[{"inputId": "q", "text": "private-message"}])
    service = AsyncMock()
    with caplog.at_level(logging.INFO, logger="uvicorn.error"):
        if failed:
            service.create_embeddings.side_effect = RuntimeError("private-message")
            with pytest.raises(RuntimeError):
                asyncio.run(create_embeddings(body, service))
        else:
            asyncio.run(create_embeddings(body, service))
    assert str(body.request_id) in caplog.text
    assert ("outcome=failed" if failed else "outcome=completed") in caplog.text
    assert "private-message" not in caplog.text
