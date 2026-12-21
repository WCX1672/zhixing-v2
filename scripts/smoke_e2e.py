"""端到端冒烟：经网关跑「登录 → 对话(SSE) → 学习进度 → 两段式下单 → 订单列表」。

依赖本地已启动的 gateway(8080) / user / course / learning / trade / aigc / agent-center / rag。
用法：agent-center/.venv/Scripts/python scripts/smoke_e2e.py
"""

from __future__ import annotations

import json
import sys

import httpx

GATEWAY = "http://localhost:8080"
PHONE = "13800000001"
PASSWORD = "123456"
AGENT_ID = 1001


def _login(client: httpx.Client) -> dict[str, str]:
    response = client.post(f"{GATEWAY}/us/auth/login", json={"phone": PHONE, "password": PASSWORD})
    response.raise_for_status()
    token = response.json()["data"]["token"]
    return {"Authorization": f"Bearer {token}"}


def _stream(client: httpx.Client, headers: dict[str, str], session_id: str, question: str) -> list[dict]:
    frames: list[dict] = []
    payload = {"question": question, "sessionId": session_id, "agentId": AGENT_ID}
    with client.stream("POST", f"{GATEWAY}/ais/chat", json=payload, headers=headers, timeout=60) as response:
        response.raise_for_status()
        for line in response.iter_lines():
            if line.startswith("data: "):
                frames.append(json.loads(line[len("data: "):]))
    assert frames, f"SSE 为空: {question}"
    assert frames[-1]["event"] == "done", frames[-1]
    assert [frame["seq"] for frame in frames] == list(range(1, len(frames) + 1)), "seq 不连续"
    return frames


def _answer(frames: list[dict]) -> str:
    return "".join(frame["data"]["delta"] for frame in frames if frame["event"] == "text")


def _tools(frames: list[dict]) -> list[str]:
    return [frame["data"]["name"] for frame in frames if frame["event"] == "tool_result"]


def main() -> int:
    with httpx.Client(timeout=20) as client:
        headers = _login(client)
        print("✓ 登录成功")

        session_id = client.post(f"{GATEWAY}/ais/sessions?agentId={AGENT_ID}", headers=headers).json()["data"][
            "sessionId"
        ]
        print(f"✓ 会话创建 {session_id}")

        recommend = _stream(client, headers, session_id, "帮我推荐一门适合零基础的课程")
        print(f"✓ 推荐意图：{recommend[-1]['data']['intent']}，工具 {_tools(recommend)}")

        progress = _stream(client, headers, session_id, "我的学习进度怎么样了")
        assert progress[-1]["data"]["intent"] == "PROGRESS", progress[-1]
        assert "query_my_progress" in _tools(progress), _tools(progress)
        print(f"✓ 学习进度：{_answer(progress).splitlines()[0][:40]}…")

        knowledge = _stream(client, headers, session_id, "线程池的核心参数怎么设置")
        sources = [frame["data"] for frame in knowledge if frame["event"] == "tool_result"]
        print(f"✓ 知识库检索：命中 {sources[0]['result'].get('total', 0) if sources else 0} 条，"
              f"意图 {knowledge[-1]['data']['intent']}")

        # 选一门还没买过的课，保证脚本可重复执行
        courses = client.get(
            f"{GATEWAY}/cs/courses", params={"page": 1, "size": 10}, headers=headers
        ).json()["data"]["list"]
        paid_ids = {
            order["courseId"]
            for order in client.get(f"{GATEWAY}/ts/orders/my", headers=headers).json()["data"]
            if order["status"] == "PAID"
        }
        target = next((course for course in courses if course["id"] not in paid_ids), courses[0])

        buy = _stream(client, headers, session_id, f"我想购买 {target['name']}")
        assert "pre_place_order" in _tools(buy), _tools(buy)
        assert "place_order" not in _tools(buy), "第一轮不应直接支付"
        print(f"✓ 预下单成功（未支付）：{target['name']}")

        confirm = _stream(client, headers, session_id, "确认支付")
        assert confirm[-1]["data"]["intent"] == "CONFIRM", confirm[-1]
        assert "place_order" in _tools(confirm), _tools(confirm)
        print("✓ 确认支付成功")

        orders = client.get(f"{GATEWAY}/ts/orders/my", headers=headers).json()["data"]
        assert orders and orders[0]["status"] == "PAID", orders
        assert orders[0]["courseId"] == target["id"], orders[0]
        print(f"✓ 订单列表：{orders[0]['orderNo']} {orders[0]['status']} {orders[0]['courseName']}")

        progress_data = client.get(f"{GATEWAY}/ls/progress/my", headers=headers).json()["data"]
        names = [course["courseName"] for course in progress_data["courses"]]
        assert target["name"] in names, names
        print(f"✓ 我的课程：{names}")

        lessons = client.get(f"{GATEWAY}/ls/courses/{target['id']}/lessons", headers=headers).json()["data"]
        lesson_progress = client.get(
            f"{GATEWAY}/ls/progress/course/{target['id']}", headers=headers
        ).json()["data"]
        print(f"✓ 课表 {len(lessons)} 节，进度记录 {len(lesson_progress)} 条")
    print("\n冒烟通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())