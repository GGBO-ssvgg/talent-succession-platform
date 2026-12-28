"""切分逻辑单元测试：不依赖任何外部服务。"""

import unittest

from app.rag.chunking import split_text

SAMPLE = """# 员工离职管理制度

## 适用范围

本制度适用于公司全体正式员工，试用期员工参照执行。

## 离职率计算口径

离职率 = 当期离职人数 / 期初在职人数 × 100%。
其中离职人数包含主动离职与被动离职，不包含退休与内部调岗。
统计周期为自然月，期初在职人数以每月 1 日零点的花名册为准。

## 关键岗位继任要求

关键岗位必须至少配备一名一年内可接任的继任候选人。
继任候选人的综合评分由技能、绩效、潜力三部分构成。
"""


class ChunkingTest(unittest.TestCase):
    def test_short_doc_single_chunk(self):
        chunks = split_text("只有一句话。", max_chars=400)
        self.assertEqual(len(chunks), 1)
        self.assertEqual(chunks[0].text, "只有一句话。")

    def test_heading_split_and_heading_recorded(self):
        chunks = split_text(SAMPLE, max_chars=120, overlap=20)
        self.assertGreater(len(chunks), 2)
        headings = {c.heading for c in chunks}
        self.assertIn("离职率计算口径", headings)
        # 标题应出现在正文中，便于模型引用
        target = [c for c in chunks if c.heading == "离职率计算口径"]
        self.assertTrue(any("离职率" in c.text for c in target))

    def test_chunk_size_and_no_empty(self):
        chunks = split_text(SAMPLE, max_chars=100, overlap=20)
        for c in chunks:
            self.assertTrue(c.text.strip())
            # 允许标题前缀带来的少量超出
            self.assertLessEqual(len(c.text), 100 + 30)

    def test_overlap_carries_context(self):
        # 用单个长章节构造必然溢出的场景（多标题文档每节独立成块，本就不该重叠）
        text = "## 长章节\n\n" + "".join(
            f"第{i}条规则的详细说明，包含若干约束条件与例外情形。" for i in range(40)
        )
        chunks = split_text(text, max_chars=100, overlap=25)
        self.assertGreater(len(chunks), 2)
        # 前一块的正文尾部，应出现在后一块中（标题前缀不影响判断）
        overlapped = any(
            chunks[i].text[-15:] in chunks[i + 1].text
            for i in range(len(chunks) - 1)
        )
        self.assertTrue(overlapped)

    def test_long_sentence_hard_cut(self):
        text = "无标点" * 200  # 600 字、无任何句读
        chunks = split_text(text, max_chars=120, overlap=0)
        self.assertGreater(len(chunks), 3)
        for c in chunks:
            self.assertLessEqual(len(c.text), 120)

    def test_index_sequential(self):
        chunks = split_text(SAMPLE, max_chars=90, overlap=10)
        self.assertEqual([c.index for c in chunks], list(range(len(chunks))))

    def test_invalid_max_chars(self):
        with self.assertRaises(ValueError):
            split_text("x", max_chars=0)


if __name__ == "__main__":
    unittest.main()
