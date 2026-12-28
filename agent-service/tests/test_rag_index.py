"""向量索引单测：不依赖网络与数据库。"""

import json
import unittest

from app.rag.index import Entry, VectorIndex, cosine


def _row(chunk_id: int, title: str, vec: list[float], text: str = "正文") -> dict:
    return {
        "id": chunk_id,
        "docId": 1,
        "docTitle": title,
        "chunkIndex": chunk_id,
        "heading": "章节",
        "text": text,
        "vector": json.dumps(vec),
        "dim": len(vec),
    }


class CosineTest(unittest.TestCase):
    def test_identical_is_one(self):
        v = (1.0, 0.0, 0.0)
        self.assertAlmostEqual(cosine(v, v, 1.0), 1.0, places=6)

    def test_orthogonal_is_zero(self):
        self.assertAlmostEqual(cosine((1.0, 0.0), (0.0, 1.0), 1.0), 0.0, places=6)

    def test_opposite_is_negative_one(self):
        self.assertAlmostEqual(cosine((1.0, 0.0), (-1.0, 0.0), 1.0), -1.0, places=6)

    def test_dim_mismatch_returns_zero(self):
        # 换过 embedding 模型时维度不一致，必须判 0 而不是算出一个假分数
        self.assertEqual(cosine((1.0, 2.0, 3.0), (1.0, 2.0), 1.0), 0.0)

    def test_zero_norm_returns_zero(self):
        self.assertEqual(cosine((0.0, 0.0), (1.0, 0.0), 1.0), 0.0)


class VectorIndexTest(unittest.TestCase):
    def setUp(self):
        self.index = VectorIndex.from_rows([
            _row(1, "离职管理制度", [1.0, 0.0, 0.0], "离职率口径"),
            _row(2, "继任管理办法", [0.0, 1.0, 0.0], "继任候选人要求"),
            _row(3, "培训管理规定", [0.7, 0.7, 0.0], "培训课时要求"),
        ])

    def test_build_and_len(self):
        self.assertEqual(len(self.index), 3)
        self.assertEqual(self.index.dims, {3: 3})

    def test_search_orders_by_score(self):
        hits = self.index.search((1.0, 0.0, 0.0), top_k=3)
        self.assertEqual(hits[0].doc_title, "离职管理制度")
        self.assertAlmostEqual(hits[0].score, 1.0, places=3)
        self.assertGreaterEqual(hits[0].score, hits[1].score)
        self.assertGreaterEqual(hits[1].score, hits[2].score)

    def test_top_k_limits_result(self):
        hits = self.index.search((1.0, 0.0, 0.0), top_k=2)
        self.assertEqual(len(hits), 2)

    def test_min_score_filters(self):
        hits = self.index.search((1.0, 0.0, 0.0), top_k=5, min_score=0.9)
        self.assertEqual([h.doc_title for h in hits], ["离职管理制度"])

    def test_no_hit_when_below_threshold(self):
        hits = self.index.search((1.0, 0.0, 0.0), top_k=5, min_score=0.99)
        self.assertEqual(len(hits), 1)  # 只有完全相同的那个

    def test_bad_vector_row_skipped(self):
        rows = [
            _row(1, "正常", [1.0, 0.0]),
            {"id": 2, "docId": 1, "docTitle": "坏数据", "vector": "not-json", "text": "x"},
            {"id": 3, "docId": 1, "docTitle": "空向量", "vector": "[]", "text": "y"},
        ]
        index = VectorIndex.from_rows(rows)
        self.assertEqual(len(index), 1)

    def test_empty_index_search(self):
        self.assertEqual(VectorIndex().search((1.0,), top_k=3), [])


class IndexEntryTest(unittest.TestCase):
    def test_norm_computed(self):
        e = Entry(chunk_id=1, doc_id=1, doc_title="t", chunk_index=0, heading="h",
                  text="x", vector=(3.0, 4.0), norm=5.0)
        self.assertEqual(e.norm, 5.0)


if __name__ == "__main__":
    unittest.main()
