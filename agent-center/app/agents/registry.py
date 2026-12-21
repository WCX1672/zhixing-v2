"""智能体注册表：新增 Agent 只需在此登记。"""

from __future__ import annotations

from app.agents.base import BaseAgent
from app.agents.router_agent import RouterAgent

_router = RouterAgent()
_AGENTS: dict[int, BaseAgent] = {_router.id(): _router}


def get_agent(agent_id: int) -> BaseAgent | None:
    return _AGENTS.get(agent_id)


def all_agents() -> list[BaseAgent]:
    return list(_AGENTS.values())