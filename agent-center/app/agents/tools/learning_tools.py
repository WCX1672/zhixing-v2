"""学习域工具：读取当前用户的学习进度。"""

from __future__ import annotations

from typing import Any

from app.agents.tools import http
from app.agents.tools.registry import ToolContext, tool


@tool("query_my_progress", "查询当前登录用户已购课程与学习进度（百分比、已学课时数）")
async def query_my_progress(ctx: ToolContext) -> Any:
    return await http.get("/ls/progress/my", ctx)


def format_progress(data: Any) -> str:
    """把进度压成 Prompt 可读的列表，同时保留课程 ID 方便后续追问。"""
    if not data or not isinstance(data, dict):
        return ""
    courses = data.get("courses") or []
    if not courses:
        return ""
    lines: list[str] = []
    for index, item in enumerate(courses, start=1):
        last = item.get("lastLessonName")
        suffix = f"，最近学到「{last}」" if last else ""
        lines.append(
            f"{index}. {item.get('courseName')}（ID={item.get('courseId')}）："
            f"已学 {item.get('learnedLessons', 0)}/{item.get('totalLessons', 0)} 节，"
            f"进度 {item.get('percent', 0)}%{suffix}"
        )
    total = data.get("learnedLessons", 0)
    total_all = data.get("totalLessons", 0)
    lines.append(f"整体：已学 {total}/{total_all} 节")
    return "\n".join(lines)