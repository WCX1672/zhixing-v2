"""Agent 层：注册工具后对外暴露注册表。"""

from app.agents.tools import course_tools  # noqa: F401  导入即注册工具
from app.agents.registry import all_agents, get_agent

__all__ = ["all_agents", "get_agent"]