"""课程域工具：回打业务网关（携带用户 Token，走用户态接口）。"""

from __future__ import annotations

from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool


@tool("query_courses", "按关键词检索课程列表，返回课程 ID、名称、价格、课时")
async def query_courses(ctx: ToolContext, keyword: str = "", size: int = 3) -> Any:
    return await http.get("/cs/courses", ctx, {"keyword": keyword, "size": size, "page": 1})


@tool("query_course_detail", "按课程 ID 查询课程详情与章节数")
async def query_course_detail(ctx: ToolContext, course_id: int) -> Any:
    return await http.get(f"/cs/courses/{course_id}", ctx)


def format_course_list(data: Any) -> str:
    """把课程列表压成适合放进 Prompt 的紧凑文本。"""
    if not data:
        return ""
    items = data.get("list") if isinstance(data, dict) else data
    if not items:
        return ""
    lines: list[str] = []
    for index, item in enumerate(items, start=1):
        lines.append(
            f"{index}. {item.get('name')}（ID={item.get('id')}，"
            f"{item.get('lessonCount', 0)} 节，￥{item.get('price', 0)}）"
            f"：{item.get('summary') or '暂无简介'}"
        )
    return "\n".join(lines)


def format_course_detail(data: Any) -> str:
    if not data:
        return ""
    return (
        f"课程：{data.get('name')}（ID={data.get('id')}）\n"
        f"价格：￥{data.get('price')}\n"
        f"课时：{data.get('lessonCount')} 节\n"
        f"简介：{data.get('summary') or '暂无'}"
    )