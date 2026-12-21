"""工具集：import 本包即完成注册。"""

from app.agents.tools.registry import ToolContext, ToolError, registry

# 导入即注册（保持副作用显式可见，避免遗漏工具）
from app.agents.tools import (  # noqa: E402,F401
    coupon_tools,
    course_tools,
    interaction_tools,
    knowledge_tools,
    learning_tools,
    trade_tools,
)

__all__ = ["registry", "ToolContext", "ToolError"]