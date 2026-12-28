"""生成绩效维度与历年绩效数据（确定性）。

输出：sql/seed/30-demo-performance.sql
每人 2024~2026 三年，总分由维度加权得出，评级按总分换算。

用法：python mock/generator/gen_performance.py
"""

import random
from pathlib import Path

SEED = 2028
EMPLOYEE_COUNT = 500
YEARS = [2024, 2025, 2026]
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "30-demo-performance.sql"

random.seed(SEED)

DIMENSIONS = [
    (1, "PERF", "业绩成果", 40),
    (2, "ABILITY", "能力表现", 25),
    (3, "TEAM", "协作贡献", 20),
    (4, "VALUE", "价值观", 15),
]


def rating_of(score: float) -> str:
    if score >= 90:
        return "S"
    if score >= 80:
        return "A"
    if score >= 70:
        return "B"
    if score >= 60:
        return "C"
    return "D"


def main():
    record_rows = []
    dim_rows = []
    record_id = 0

    for eid in range(1, EMPLOYEE_COUNT + 1):
        base = random.uniform(68, 88)
        trend = random.choice([-4, -2, 0, 2, 4])
        for idx, year in enumerate(YEARS):
            record_id += 1
            dim_scores = []
            for _, _, _, weight in DIMENSIONS:
                score = min(100.0, max(0.0, base + trend * idx + random.uniform(-7, 7)))
                dim_scores.append(round(score, 2))
            total = round(sum(s * w for s, (_, _, _, w) in zip(dim_scores, DIMENSIONS)) / 100, 2)
            rating = rating_of(total)

            record_rows.append(
                f"({record_id}, {eid}, 0, {year}, 'YEAR', {total}, '{rating}', NULL, NULL)"
            )
            for (dim_id, _, _, _), score in zip(DIMENSIONS, dim_scores):
                dim_rows.append(f"({record_id}, {dim_id}, {score})")

    lines = [
        "-- 自动生成：mock/generator/gen_performance.py（种子 2028，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "INSERT IGNORE INTO `performance_dimension` (`id`,`dim_code`,`dim_name`,`weight`,`sort_no`) VALUES",
        ",\n".join(f"  ({i}, '{code}', '{name}', {w}, {i})" for i, code, name, w in DIMENSIONS) + ";",
        "",
        "INSERT IGNORE INTO `performance_record` (`id`,`employee_id`,`dept_id`,`perf_year`,`perf_period`,"
        "`score`,`rating`,`rank_in_dept`,`comment`) VALUES",
        ",\n".join(f"  {r}" for r in record_rows) + ";",
        "",
        "INSERT IGNORE INTO `performance_dim_record` (`record_id`,`dimension_id`,`score`) VALUES",
        ",\n".join(f"  {r}" for r in dim_rows) + ";",
        "",
        "UPDATE `performance_record` r JOIN `employee` e ON e.id = r.employee_id SET r.dept_id = e.dept_id;",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: records={len(record_rows)} dim_rows={len(dim_rows)}")


if __name__ == "__main__":
    main()
