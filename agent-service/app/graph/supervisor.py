"""Supervisor 入口（兼容层）。

编排已迁移到 LangGraph 图（见 `workflow.py`），提示词与常量在 `prompts.py`。
本文件保留原有导出名，`main.py` 等调用方无需改动。

    main.py ──> supervisor.stream_reply ──> workflow.GRAPH (StateGraph)
"""

from .prompts import (  # noqa: F401  兼容旧引用
    MAX_ROUNDS,
    MAX_TOOL_CHARS,
    PAGE_HINTS,
    SYSTEM_PROMPT,
    build_system_prompt,
)
from .workflow import GRAPH, build_graph, stream_reply  # noqa: F401

__all__ = [
    "GRAPH",
    "MAX_ROUNDS",
    "MAX_TOOL_CHARS",
    "PAGE_HINTS",
    "SYSTEM_PROMPT",
    "build_graph",
    "build_system_prompt",
    "stream_reply",
]
