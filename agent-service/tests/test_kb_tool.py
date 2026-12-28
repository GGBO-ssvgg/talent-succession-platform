"""kb_search 工具单测：打桩知识库，验证返回结构与权限拦截。"""

import unittest
from unittest.mock import patch

from app.rag.embedding import EmbeddingUnavailable
from app.rag.index import Hit
from app.tools.registry import registry


class FakeKB:
    def __init__(self, hits=None, error=None):
        self.hits = hits or []
        self.error = error
        self.calls = []

    async def search(self, query, top_k=None, min_score=None):
        self.calls.append({"query": query, "top_k": top_k})
        if self.error:
            raise self.error
        return self.hits


def _hit(title="离职管理制度", heading="离职率计算口径", text="离职率 = 当期离职人数 / 期初在职人数 × 100%", score=0.87):
    return Hit(doc_title=title, heading=heading, text=text, score=score, chunk_index=0)


CTX = {"permissions": ["kb:read"]}


class KbSearchToolTest(unittest.IsolatedAsyncioTestCase):
    async def test_returns_citations(self):
        fake = FakeKB(hits=[_hit(), _hit(title="继任管理办法", score=0.72)])
        with patch("app.tools.kb_tools.kb", fake):
            result = await registry.call("kb_search", {"query": "离职率怎么算"}, CTX)
        self.assertEqual(result["total"], 2)
        self.assertEqual(result["items"][0]["cite"], "[1]")
        self.assertEqual(result["items"][1]["cite"], "[2]")
        self.assertIn("docTitle", result["items"][0])
        self.assertIn("归属", result["items"][0]["text"] + "归属")  # 文本原样透出
        self.assertIn("命中 2 段", result["summary"])

    async def test_no_hit_gives_guard_hint(self):
        with patch("app.tools.kb_tools.kb", FakeKB(hits=[])):
            result = await registry.call("kb_search", {"query": "不存在的制度"}, CTX)
        self.assertEqual(result["total"], 0)
        self.assertEqual(result["items"], [])
        # 必须明确提示"不要编造"，否则模型容易用常识补全
        self.assertIn("不要凭记忆编造", result["hint"])

    async def test_top_k_clamped(self):
        fake = FakeKB(hits=[_hit()])
        with patch("app.tools.kb_tools.kb", fake):
            await registry.call("kb_search", {"query": "制度", "top_k": 999}, CTX)
            await registry.call("kb_search", {"query": "制度", "top_k": 0}, CTX)
        self.assertEqual(fake.calls[0]["top_k"], 8)
        self.assertEqual(fake.calls[1]["top_k"], 1)

    async def test_embedding_unavailable_raises_clear_error(self):
        fake = FakeKB(error=EmbeddingUnavailable("余额不足"))
        with patch("app.tools.kb_tools.kb", fake):
            with self.assertRaises(RuntimeError) as ctx:
                await registry.call("kb_search", {"query": "离职率"}, CTX)
        # 要和"没有检索到"区分开，否则模型会答成"制度里没规定"
        self.assertIn("知识库检索暂不可用", str(ctx.exception))
        self.assertIn("余额不足", str(ctx.exception))

    async def test_permission_denied(self):
        with patch("app.tools.kb_tools.kb", FakeKB(hits=[_hit()])):
            with self.assertRaises(PermissionError):
                await registry.call("kb_search", {"query": "离职率"}, {"permissions": []})

    async def test_empty_query_rejected(self):
        with patch("app.tools.kb_tools.kb", FakeKB(hits=[_hit()])):
            with self.assertRaises(ValueError):
                await registry.call("kb_search", {"query": "   "}, CTX)

    async def test_snippet_truncated(self):
        long_text = "很长的制度原文" * 200
        with patch("app.tools.kb_tools.kb", FakeKB(hits=[_hit(text=long_text)])):
            result = await registry.call("kb_search", {"query": "制度"}, CTX)
        self.assertLessEqual(len(result["items"][0]["text"]), 600)


if __name__ == "__main__":
    unittest.main()
