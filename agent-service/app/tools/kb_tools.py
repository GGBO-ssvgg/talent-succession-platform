"""知识库检索工具。

与业务工具的区别：业务工具查数据库结构化数据，本工具查制度/规范类文档原文。
回答必须带引用来源，且只允许基于返回片段作答——无命中就说没查到，禁止用模型记忆补。
"""

from __future__ import annotations

import logging

from ..rag.embedding import EmbeddingUnavailable
from ..rag.store import kb
from .registry import registry

logger = logging.getLogger(__name__)

SNIPPET_LIMIT = 600


@registry.register(
    name="kb_search",
    description="检索公司制度、流程、规范类文档原文（如离职率口径、继任要求、晋升条件、培训规定、绩效规则）。"
                "返回若干原文片段及来源（文档标题 + 章节）与相似度分数。"
                "凡是问“怎么规定 / 口径是什么 / 流程怎么走 / 条件或标准是多少 / 怎么计算”——"
                "以及问某个分数、指标、等级是【怎么构成的 / 由哪些部分组成 / 包含哪些项 / 各项权重或比例是多少 / "
                "按什么维度评分】——都必须调用本工具，不要凭印象罗列构成项。"
                "注意：员工人数、名单等结构化数据请用其它工具，不要用本工具。",
    parameters={
        "type": "object",
        "properties": {
            "query": {"type": "string", "description": "检索语句，用制度里的说法，如「离职率的计算口径」"},
            "top_k": {"type": "integer", "description": "返回片段数，默认 5，最多 8"},
        },
        "required": ["query"],
    },
    permission="kb:read",
    timeout=30.0,
    owner="knowledge-base",
)
async def kb_search(query: str, top_k: int = 5, ctx: dict | None = None) -> dict:
    query = (query or "").strip()
    if not query:
        raise ValueError("检索语句不能为空")
    try:
        # 注意不能用 `top_k or 5`：0 是合法输入，应被钳到 1 而不是被当成缺省值
        raw = 5 if top_k is None else int(top_k)
        top_k = max(1, min(raw, 8))
    except (TypeError, ValueError):
        top_k = 5

    try:
        hits = await kb.search(query, top_k=top_k)
    except EmbeddingUnavailable as e:
        # 明确区分"知识库没建好"和"没检索到"，否则模型会误答成"制度里没有规定"
        raise RuntimeError(f"知识库检索暂不可用：{e}") from e

    if not hits:
        return {
            "summary": "未检索到相关制度片段",
            "total": 0,
            "items": [],
            "hint": "知识库中可能没有该主题的文档，或问法与文档差距过大；不要凭记忆编造制度内容",
        }

    items = []
    for i, h in enumerate(hits, start=1):
        items.append({
            "cite": f"[{i}]",
            "docTitle": h.doc_title,
            "heading": h.heading,
            "text": h.text[:SNIPPET_LIMIT],
            "score": h.score,
        })
    return {
        "summary": f"命中 {len(items)} 段，最高相似度 {items[0]['score']}",
        "total": len(items),
        "items": items,
        "hint": "回答时在句末标注 [1][2] 对应来源；只依据上述片段作答，片段未覆盖的部分明确说明未查到",
    }
