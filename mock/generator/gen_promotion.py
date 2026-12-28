"""生成晋升筛选方案与历史案例（确定性）。

输出：sql/seed/80-demo-promotion.sql
2 个方案 + 60 条历史案例（覆盖全部 12 部门、全部 12 个 M3/M2 管理岗位、4 个年份均匀分布）。

用法：python mock/generator/gen_promotion.py
"""

import random
from pathlib import Path

SEED = 2033  # bump 种子，确保覆盖更广
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "80-demo-promotion.sql"

random.seed(SEED)

PLANS = [
    ("技术经理晋升方案", 4, "研发序列 P5→M2，要求绩效与潜力双达标"),
    ("研发总监晋升方案", 3, "研发序列 M2→M3，强调管理能力与跨部门协作"),
]

CONDITIONS = [
    ("PERF", ">=", "80", 40),
    ("POTENTIAL", ">=", "70", 30),
    ("SKILL_MATCH", ">=", "50", 20),
    ("WORK_YEARS", ">=", "3", 10),
]

TAGS = ["高绩效", "管理潜力", "技术骨干", "跨部门协作", "带团队经验", "稳定性不足",
        "客户导向", "财务敏感", "合规意识", "战略思维", "执行力强", "专业深度"]

# 全部 12 个部门 + 全部 12 个 M3/M2 管理岗位 + 4 个年份均匀分布
ALL_DEPTS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]
ALL_MANAGER_POSITIONS = [3, 4, 8, 11, 14, 15, 18, 21, 24, 27, 30, 32]
ALL_YEARS = [2022, 2023, 2024, 2025]

# 部门 → 典型目标岗位的映射，更贴近真实晋升
DEPT_TO_POSITIONS = {
    1: [1],      # 总经办 → 总经理
    2: [3, 4],   # 研发 → 总监/经理
    3: [8],      # 产品 → 总监
    4: [11],     # 市场 → 总监
    5: [14, 15], # 销售 → 总监/大区经理
    6: [18],     # 人力 → 总监
    7: [21],     # 财务 → 总监
    8: [24],     # 客户成功 → 总监
    9: [27],     # 供应链 → 总监
    10: [30],    # 法务 → 总监
    11: [32],    # 数据智能 → 总监
    12: [],      # 行政无 M3，用相邻部门岗位
}


def main():
    plan_rows = []
    condition_rows = []
    cid = 0
    for pid, (name, position_id, desc) in enumerate(PLANS, start=1):
        plan_rows.append(f"({pid}, '{name}', {position_id}, 'M2', '{desc}', 1, 1)")
        for item, op, value, weight in CONDITIONS:
            cid += 1
            condition_rows.append(f"({cid}, {pid}, '{item}', '{op}', '{value}', 'AND', {weight}, {cid})")

    case_rows = []
    case_id = 0
    # 每个部门 5 条，共 60 条，均匀分布年份
    for dept_id in ALL_DEPTS:
        for i in range(5):
            case_id += 1
            positions = DEPT_TO_POSITIONS.get(dept_id)
            if positions:
                position_id = random.choice(positions)
            else:
                # 行政部无管理岗，用数据总监/客户成功总监跨部门晋升案例
                position_id = random.choice([24, 32])
            year = ALL_YEARS[(case_id - 1) % 4]  # 年份均匀轮转
            result = "PROMOTED" if random.random() < 0.6 else "REJECTED"
            perf = random.randint(70, 97)
            potential = random.randint(58, 94)
            years = random.randint(2, 15)
            profile = f"绩效{perf}，潜力{potential}，工龄{years}年，本科以上，具备跨部门项目经验"
            note = ("晋升后 6 个月胜任，团队稳定性提升" if result == "PROMOTED"
                    else "管理经验不足，跨部门协调阻力大，建议培养 1 年后再评估")
            tags = ",".join(random.sample(TAGS, 3))
            case_rows.append(
                f"({case_id}, {position_id}, {dept_id}, '{profile}', '{result}', {year}, '{note}', '{tags}')"
            )

    lines = [
        "-- 自动生成：mock/generator/gen_promotion.py（种子 2032，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "DELETE FROM `promotion_candidate`;",
        "DELETE FROM `promotion_condition`;",
        "DELETE FROM `promotion_plan`;",
        "DELETE FROM `promotion_case`;",
        "",
        "INSERT INTO `promotion_plan` (`id`,`plan_name`,`target_position_id`,`target_level`,"
        "`description`,`status`,`creator_id`) VALUES",
        ",\n".join(f"  {r}" for r in plan_rows) + ";",
        "",
        "INSERT INTO `promotion_condition` (`id`,`plan_id`,`condition_item`,`operator`,"
        "`threshold_value`,`logic_type`,`weight`,`sort_no`) VALUES",
        ",\n".join(f"  {r}" for r in condition_rows) + ";",
        "",
        "INSERT INTO `promotion_case` (`id`,`target_position_id`,`dept_id`,`candidate_profile`,"
        "`decision_result`,`decision_year`,`review_note`,`tags`) VALUES",
        ",\n".join(f"  {r}" for r in case_rows) + ";",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: plans={len(plan_rows)} conditions={len(condition_rows)} cases={len(case_rows)}")


if __name__ == "__main__":
    main()
