"""生成人才池参数与流失预警规则（确定性）。

输出：sql/seed/60-demo-pool-churn.sql
每个部门配置 P（专业）/ M（管理）两条人才池参数；4 条预警规则。

用法：python mock/generator/gen_pool_churn.py
"""

import random
from pathlib import Path

SEED = 2031
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "60-demo-pool-churn.sql"

random.seed(SEED)

DEPARTMENTS = 12

RULES = [
    ("绩效持续下滑的老员工", '[{"field":"workYears","op":">=","value":"5"},{"field":"perfTrend","op":"<=","value":"-3"}]', 30, 3, "DEPT_MANAGER"),
    ("潜力明显偏低", '[{"field":"potentialScore","op":"<","value":"65"}]', 25, 1, "DEPT_MANAGER"),
    ("近期绩效不达标", '[{"field":"perfLatest","op":"<","value":"70"}]', 25, 2, "DEPT_MANAGER"),
    ("技能面过窄", '[{"field":"skillCount","op":"<","value":"4"}]', 20, 1, "HR"),
]

# 演示用已处置预警：覆盖 level 1/2/3 × handle_status 0/1/2/3。
# (id, employee_id, level, risk_score, handle_status, days_ago, trigger_rules, trigger_desc)
DEMO_WARNINGS = [
    (9001, 3, 1, 45.00, 0, 3, "潜力明显偏低、技能面过窄", "潜力 62 分低于阈值 65；技能仅 3 项低于阈值 4"),
    (9002, 27, 2, 50.00, 0, 4, "近期绩效不达标、技能面过窄", "最近绩效 66 分低于 70；技能仅 3 项"),
    (9003, 58, 3, 80.00, 0, 2, "绩效持续下滑的老员工、近期绩效不达标、潜力明显偏低", "工龄 8 年绩效连续两年下滑；最近绩效 58；潜力 60"),
    (9004, 91, 2, 45.00, 0, 5, "近期绩效不达标、潜力明显偏低", "最近绩效 68 分；潜力 63 分"),
    (9005, 120, 1, 45.00, 1, 6, "潜力明显偏低、技能面过窄", "潜力 61 分；技能 3 项"),
    (9006, 155, 2, 50.00, 1, 7, "近期绩效不达标、技能面过窄", "最近绩效 65 分；技能 3 项"),
    (9007, 188, 3, 85.00, 1, 8, "绩效持续下滑的老员工、近期绩效不达标、潜力明显偏低", "工龄 9 年绩效下滑 12 分；潜力 58 分"),
    (9008, 219, 3, 75.00, 1, 9, "绩效持续下滑的老员工、技能面过窄", "工龄 6 年绩效下滑 5 分；技能 3 项"),
    (9009, 260, 2, 50.00, 2, 20, "近期绩效不达标、潜力明显偏低", "最近绩效 67 分；潜力 64 分"),
    (9010, 291, 1, 45.00, 2, 18, "潜力明显偏低、技能面过窄", "潜力 60 分；技能 3 项"),
    (9011, 322, 3, 80.00, 2, 25, "绩效持续下滑的老员工、近期绩效不达标", "工龄 7 年绩效下滑 9 分；最近绩效 62 分"),
    (9012, 353, 2, 45.00, 2, 15, "近期绩效不达标、技能面过窄", "最近绩效 69 分；技能 3 项"),
    (9013, 384, 1, 45.00, 3, 30, "潜力明显偏低、技能面过窄", "潜力 64 分；技能 3 项（经核实为评估口径偏差）"),
    (9014, 415, 2, 45.00, 3, 28, "近期绩效不达标、技能面过窄", "最近绩效 69 分；技能 3 项（经核实部门填报错误）"),
    (9015, 446, 3, 75.00, 3, 22, "绩效持续下滑的老员工、近期绩效不达标", "工龄 6 年绩效下滑 6 分；经核实为转岗过渡期"),
    (9016, 477, 1, 45.00, 3, 12, "潜力明显偏低、技能面过窄", "潜力 63 分；技能 3 项（经核实技能台账未更新）"),
    (9800, 101, 2, 50.00, 2, 16, "近期绩效不达标、技能面过窄", "总经办综合岗，最近绩效 68 分；技能 3 项"),
]

# 处置流水：(log_id, warning_id, action, remark, days_ago)
DEMO_LOGS = [
    (9101, 9005, "跟进中", "已安排部门经理面谈，制定保留方案", 5),
    (9102, 9006, "跟进中", "拟调整岗位职责，观察 1 个月", 6),
    (9103, 9007, "跟进中", "已上报 HRBP，启动保留谈判", 7),
    (9104, 9008, "跟进中", "安排导师辅导，两周后复核", 8),
    (9201, 9009, "跟进中", "沟通薪酬调整方案", 16),
    (9202, 9009, "已解除", "薪酬调整落地，员工确认留任", 3),
    (9203, 9010, "已解除", "轮岗后绩效与潜力回升", 4),
    (9204, 9011, "跟进中", "安排管理培训", 20),
    (9205, 9011, "已解除", "培训后状态改善，风险解除", 5),
    (9206, 9012, "已解除", "部门绩效目标调整后复核通过", 6),
    (9301, 9013, "误报", "评估口径偏差，实际潜力为 78 分", 21),
    (9302, 9014, "误报", "部门绩效填报错误，实际为 76 分", 19),
    (9303, 9015, "误报", "转岗过渡期，不构成流失风险", 15),
    (9304, 9016, "误报", "技能台账滞后，实际技能 5 项", 9),
    (9801, 9800, "跟进中", "安排总经办内部轮岗", 15),
    (9802, 9800, "已解除", "轮岗后绩效回升，风险解除", 4),
]


def main():
    pool_rows = []
    rid = 0
    for dept in range(1, DEPARTMENTS + 1):
        for level in ("P", "M"):
            rid += 1
            turnover = round(random.uniform(5, 15), 1)
            growth = round(random.uniform(3, 20), 1)
            reserve = 1 if level == "M" else 2
            pool_rows.append(
                f"({rid}, {dept}, '{level}', {turnover}, {growth}, {reserve}, 1)"
            )

    rule_rows = [
        f"({i}, '{name}', '{cond}', {score}, {level}, 1, '{notify}')"
        for i, (name, cond, score, level, notify) in enumerate(RULES, start=1)
    ]

    warning_rows = []
    for wid, eid, level, score, status, days, rules, detail in DEMO_WARNINGS:
        rules_sql = "[" + ", ".join(rules.split("、")) + "]"
        desc_sql = "命中规则：" + rules + "；" + detail
        handler = "NULL" if status == 0 else "1"
        handle_time = "NULL" if status == 0 else f"NOW() - INTERVAL {days - 1} DAY"
        warning_rows.append(
            f"({wid}, {eid}, (SELECT dept_id FROM employee WHERE id = {eid}), {score}, "
            f"{level}, '{rules_sql}', '{desc_sql}', NOW() - INTERVAL {days} DAY, "
            f"{status}, {handler}, {handle_time})"
        )

    log_rows = [
        f"({lid}, {wid}, '{action}', '{remark}', 1, NOW() - INTERVAL {days} DAY)"
        for lid, wid, action, remark, days in DEMO_LOGS
    ]

    lines = [
        "-- 自动生成：mock/generator/gen_pool_churn.py（种子 2031，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "DELETE FROM `talent_pool_calc`;",
        "DELETE FROM `talent_pool_config`;",
        "DELETE FROM `churn_warning_log`;",
        "DELETE FROM `churn_warning`;",
        "DELETE FROM `churn_rule`;",
        "",
        "INSERT INTO `talent_pool_config` (`id`,`dept_id`,`position_level`,`turnover_rate`,"
        "`growth_rate`,`reserve_ratio`,`min_capacity`) VALUES",
        ",\n".join(f"  {r}" for r in pool_rows) + ";",
        "",
        "INSERT INTO `churn_rule` (`id`,`rule_name`,`rule_condition`,`risk_score`,`warning_level`,"
        "`enabled`,`notify_to`) VALUES",
        ",\n".join(f"  {r}" for r in rule_rows) + ";",
        "",
        "-- 演示预警：覆盖 level 1/2/3 与 handle_status 0/1/2/3",
        "INSERT INTO `churn_warning` (`id`,`employee_id`,`dept_id`,`risk_score`,`warning_level`,"
        "`trigger_rules`,`trigger_desc`,`warning_time`,`handle_status`,`handler_id`,`handle_time`) VALUES",
        ",\n".join(f"  {r}" for r in warning_rows) + ";",
        "",
        "INSERT INTO `churn_warning_log` (`id`,`warning_id`,`action`,`remark`,`operator_id`,"
        "`create_time`) VALUES",
        ",\n".join(f"  {r}" for r in log_rows) + ";",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: pool_configs={len(pool_rows)} rules={len(rule_rows)} "
          f"warnings={len(warning_rows)} logs={len(log_rows)}")


if __name__ == "__main__":
    main()
