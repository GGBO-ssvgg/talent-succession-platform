"""生成指标定义、模型日志与报表模板（确定性）。

输出：sql/seed/90-demo-analytics.sql

用法：python mock/generator/gen_analytics.py
"""

from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "90-demo-analytics.sql"

METRICS = [
    ("churn_rate", "人才流失率", "talent_flow", "%", "离职人数 / 全部员工数", "employee", 2),
    ("hire_rate", "入职率", "talent_flow", "%", "近一年入职人数 / 在职人数", "employee", 2),
    ("team_integrity", "梯队完整度", "team_health", "%", "有候选池的关键岗位 / 关键岗位总数", "key_position,succession_candidate", 2),
    ("reserve_adequacy", "储备充足率", "team_health", "%", "一年内可接班人数达标的关键岗位 / 关键岗位总数", "key_position,succession_candidate", 2),
    ("high_risk_ratio", "岗位风险占比", "team_health", "%", "高危关键岗位 / 关键岗位总数", "key_position,position_risk", 2),
    ("promotion_rate", "晋升率", "promotion", "%", "当年晋升人数 / 在职人数", "promotion_case,employee", 2),
    ("avg_perf", "平均绩效", "performance", "分", "最近年度绩效均值", "performance_record", 2),
    ("avg_potential", "平均潜力", "performance", "分", "最新潜力评估均值", "potential_assessment", 2),
]

LOGS = [
    ("potential", "潜力评分模型", "TRAIN", '{"weights":"entropy","indicators":6}', 0.72, 500, "v1", "潜力总分与 HR 评级相关系数 0.72"),
    ("churn", "流失预警模型", "EVAL", '{"algorithm":"rules+heuristic","threshold":40}', 0.81, 458, "v1", "规则版，AUC 待补离线模型"),
    ("match", "岗位匹配模型", "TRAIN", '{"method":"coverage","weights":{"skill":0.4,"perf":0.3,"potential":0.3}}', 0.68, 500, "v1", "候选排序与专家 Top5 重合 3/5"),
    ("potential", "潜力评分模型", "RETRAIN", '{"weights":"entropy","indicators":6,"seed":2029}', 0.74, 500, "v2", "补充技能广度指标后重训"),
]

TEMPLATES = [
    ("部门人才盘点", "analytics", "按部门统计人数、平均绩效、潜力与预警数量", '{"chart":"table"}'),
    ("梯队健康度月报", "analytics", "关键岗位完整性、储备充足率与风险分布", '{"chart":"bar,pie"}'),
]


def main():
    metric_rows = [
        f"({i}, '{code}', '{name}', '{group}', '{unit}', '{formula}', '{tables}', {scope}, {i}, 1)"
        for i, (code, name, group, unit, formula, tables, scope) in enumerate(METRICS, start=1)
    ]
    log_rows = [
        f"({i}, '{code}', '{name}', '{ttype}', '{params}', {acc}, {size}, '{version}', NOW(), 'system', '{remark}')"
        for i, (code, name, ttype, params, acc, size, version, remark) in enumerate(LOGS, start=1)
    ]
    template_rows = [
        f"({i}, '{name}', '{module}', '{desc}', '{config}', 1)"
        for i, (name, module, desc, config) in enumerate(TEMPLATES, start=1)
    ]

    lines = [
        "-- 自动生成：mock/generator/gen_analytics.py（请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "DELETE FROM `metric_def`;",
        "DELETE FROM `ai_model_log`;",
        "DELETE FROM `report_template`;",
        "",
        "INSERT INTO `metric_def` (`id`,`metric_code`,`metric_name`,`metric_group`,`unit`,"
        "`formula_desc`,`source_tables`,`scope_type`,`sort_no`,`enabled`) VALUES",
        ",\n".join(f"  {r}" for r in metric_rows) + ";",
        "",
        "INSERT INTO `ai_model_log` (`id`,`model_code`,`model_name`,`train_type`,`train_params`,"
        "`accuracy`,`dataset_size`,`version`,`train_time`,`operator`,`remark`) VALUES",
        ",\n".join(f"  {r}" for r in log_rows) + ";",
        "",
        "INSERT INTO `report_template` (`id`,`template_name`,`biz_module`,`description`,"
        "`config_json`,`status`) VALUES",
        ",\n".join(f"  {r}" for r in template_rows) + ";",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: metrics={len(metric_rows)} logs={len(log_rows)} templates={len(template_rows)}")


if __name__ == "__main__":
    main()
