"""生成潜力指标与员工潜力评估（确定性）。

输出：sql/seed/40-demo-potential.sql
每人 2026 年度一条评估，总分 = Σ(指标值 × 权重)/100。

用法：python mock/generator/gen_potential.py
"""

import json
import random
from pathlib import Path

SEED = 2029
EMPLOYEE_COUNT = 500
YEAR = 2026
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "40-demo-potential.sql"

random.seed(SEED)

INDICATORS = [
    (1, "LEARN", "学习敏锐度", 25),
    (2, "PERF_TREND", "绩效趋势", 25),
    (3, "LEAD_WILL", "领导意愿", 15),
    (4, "CROSS_EXP", "跨部门经验", 10),
    (5, "SKILL_BREADTH", "技能广度", 15),
    (6, "STABILITY", "稳定性", 10),
]


def level_of(total: float) -> str:
    if total >= 85:
        return "高潜"
    if total >= 70:
        return "中潜"
    return "一般"


def main():
    assessment_rows = []
    for eid in range(1, EMPLOYEE_COUNT + 1):
        values = {}
        total = 0.0
        # 每 8 人安排 1 名高潜（指标值 85~97），保证高潜/中潜/一般三档都有足够样本
        high_potential = eid % 8 == 0
        for _, code, _, weight in INDICATORS:
            value = round(random.uniform(85, 97) if high_potential else random.uniform(45, 88), 1)
            values[code] = value
            total += value * weight
        total = round(total / 100, 2)
        payload = json.dumps(values, ensure_ascii=False).replace('"', '\\"')
        assessment_rows.append(
            f"({eid}, {eid}, 0, {YEAR}, '{payload}', {total}, '{level_of(total)}', 'v1', NULL)"
        )

    lines = [
        "-- 自动生成：mock/generator/gen_potential.py（种子 2029，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "INSERT IGNORE INTO `potential_indicator` (`id`,`indicator_code`,`indicator_name`,`weight`,"
        "`max_score`,`sort_no`) VALUES",
        ",\n".join(f"  ({i}, '{code}', '{name}', {w}, 100, {i})" for i, code, name, w in INDICATORS) + ";",
        "",
        "DELETE FROM `potential_assessment`;",
        "INSERT INTO `potential_assessment` (`id`,`employee_id`,`dept_id`,`assess_year`,"
        "`indicator_values`,`total_score`,`level`,`model_version`,`assessor_id`) VALUES",
        ",\n".join(f"  {r}" for r in assessment_rows) + ";",
        "",
        "UPDATE `potential_assessment` p JOIN `employee` e ON e.id = p.employee_id SET p.dept_id = e.dept_id;",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: indicators={len(INDICATORS)} assessments={len(assessment_rows)}")


if __name__ == "__main__":
    main()
