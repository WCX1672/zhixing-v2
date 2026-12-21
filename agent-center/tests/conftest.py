"""测试前置：在导入 app 之前固定环境变量，避免污染真实数据目录。"""

from __future__ import annotations

import os
import tempfile

_TMP = tempfile.mkdtemp(prefix="agent-center-test-")
os.environ["AGENT_DB_PATH"] = os.path.join(_TMP, "agent_center.db")
os.environ["AGENT_CHECKPOINT_DB_PATH"] = os.path.join(_TMP, "checkpoints.db")
os.environ["LLM_PROVIDER"] = "mock"
os.environ["AGENT_APP_KEY"] = "zhixing-web"
os.environ["AGENT_APP_SECRET"] = "zhixing-web-secret"
# 故意指向不可达地址，验证工具失败时的降级行为
os.environ["BUSINESS_GATEWAY_URL"] = "http://127.0.0.1:1"
os.environ["TOOL_TIMEOUT"] = "1"

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from app.main import app  # noqa: E402


@pytest.fixture(scope="session")
def client():
    with TestClient(app) as test_client:
        yield test_client


@pytest.fixture(scope="session")
def auth_headers(client: TestClient) -> dict[str, str]:
    response = client.post(
        "/auth/token", json={"app_key": "zhixing-web", "app_secret": "zhixing-web-secret"}
    )
    assert response.status_code == 200, response.text
    return {"Authorization": f"Bearer {response.json()['token']}"}