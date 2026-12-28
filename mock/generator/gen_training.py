"""生成课程库与学习路径模板（确定性）。

输出：sql/seed/70-demo-training.sql
课程与技能一一对应（课程 i 覆盖技能 i），便于短板诊断直接命中。

用法：python mock/generator/gen_training.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_skills import CATEGORIES  # noqa: E402

OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "70-demo-training.sql"

PROVIDERS = ["内部讲师", "外部机构", "在线平台"]


def main():
    category_rows = []
    course_rows = []
    skill_id = 0
    for cid, (cat_name, skills) in enumerate(CATEGORIES, start=1):
        category_rows.append(f"({cid}, 0, '{cat_name}', {cid * 10})")
        for name in skills:
            skill_id += 1
            difficulty = 1 + (skill_id % 3)
            duration = 6 + (skill_id % 4) * 4
            provider = PROVIDERS[skill_id % len(PROVIDERS)]
            course_rows.append(
                f"({skill_id}, {cid}, '{name}实战课', 'ONLINE', '{skill_id}', NULL, {difficulty}, {duration}.0, "
                f"'{provider}', '围绕{name}的核心方法与实操练习')"
            )

    # 模板节点：(stage_no, course_id)，课程 id 与技能 id 对应
    templates = [
        ("研发晋升路径", 3, "P5-P6", "研发序列从高级工程师到技术负责人的能力补齐",
         [(1, 1), (1, 3), (2, 4), (2, 24)]),   # Java / MySQL / Redis / 项目管理
        ("管理能力提升", 4, "M2-M3", "新任技术经理的管理基本功",
         [(1, 19), (1, 46), (2, 20), (2, 21)]),  # 团队管理 / 沟通表达 / 目标管理 / 跨部门协作
        ("数据分析进阶", 32, "P5-P7", "面向业务的数据分析能力提升",
         [(1, 41), (2, 42), (3, 44)]),          # SQL 查询 / 指标体系设计 / A/B 测试
    ]

    template_rows = []
    node_rows = []
    node_id = 0
    durations = {i: 6 + (i % 4) * 4 for i in range(1, skill_id + 1)}
    nodes_by_template: dict[int, list[tuple[int, int, int, int]]] = {}
    for tid, (name, position_id, level, desc, nodes) in enumerate(templates, start=1):
        total = sum(durations[c] for _, c in nodes)
        template_rows.append(
            f"({tid}, '{name}', {position_id}, '{level}', {total}.0, '{desc}', 1)"
        )
        nodes_by_template[tid] = []
        for seq, (stage, course_id) in enumerate(nodes, start=1):
            node_id += 1
            stage_name = "基础补强" if stage == 1 else ("进阶提升" if stage == 2 else "实战应用")
            node_rows.append(
                f"({node_id}, {tid}, {stage}, '{stage_name}', {course_id}, {seq}, NULL, 1, '{course_id}')"
            )
            nodes_by_template[tid].append((node_id, course_id, stage, seq))

    # ---------- 员工学习路径实例（覆盖 status 1 进行中 / 2 已完成 / 3 已终止） ----------
    # (instance_id, employee_id, template_id, status, progress, start_date, end_date, gap_skills)
    instances = [
        (101, 1, 1, 1, 45, "2026-08-01", "2026-12-31", "微服务架构,项目管理"),
        (102, 2, 2, 1, 30, "2026-09-01", "2027-01-31", "团队管理,跨部门协作"),
        (103, 3, 1, 2, 100, "2026-03-01", "2026-09-30", "MySQL,项目管理"),
        (104, 4, 3, 2, 100, "2026-02-01", "2026-08-31", "指标体系设计,A/B 测试"),
        (105, 5, 2, 3, 60, "2026-05-01", "2026-08-31", "沟通表达,目标管理"),
        (106, 6, 3, 3, 20, "2026-07-01", "2026-11-30", "SQL 查询,数据分析"),
        (107, 7, 1, 1, 70, "2026-06-01", "2026-12-31", "Redis,项目管理"),
        (108, 8, 3, 2, 100, "2026-01-01", "2026-07-31", "数据分析,指标建模"),
    ]
    target_positions = {1: 3, 2: 32, 3: 32}

    instance_rows = []
    task_rows = []
    task_id = 200
    for iid, eid, tid, status, progress, start, end, gaps in instances:
        instance_rows.append(
            f"({iid}, {tid}, {eid}, (SELECT dept_id FROM employee WHERE id = {eid}), "
            f"{target_positions[tid]}, '{gaps}', '{start}', '{end}', {progress}.0, {status}, 'HR')"
        )
        for idx, (nid, course_id, stage, seq) in enumerate(nodes_by_template[tid], start=1):
            task_id += 1
            if status == 2:
                task_status, score, finish = 2, f"{88 + (idx % 8)}.0", f"'{end}'"
            elif status == 1:
                task_status, score, finish = (2, "86.0", f"'{start}'") if idx == 1 else \
                    (1, "NULL", "NULL") if idx == 2 else (0, "NULL", "NULL")
            else:  # 已终止
                task_status, score, finish = (2, "84.0", f"'{start}'") if idx == 1 else (0, "NULL", "NULL")
            task_rows.append(
                f"({task_id}, {iid}, {nid}, {course_id}, {stage}, {seq}, {task_status}, "
                f"{score}, {finish}, 0, NOW(), NOW())"
            )

    # ---------- 培训效果（已完成路径实测 + 进行中路径模拟） ----------
    effect_rows = [
        "(301, 103, 3, (SELECT dept_id FROM employee WHERE id = 3), 96.00, 91.00, 68.50, 84.20, 15.70, 0)",
        "(302, 104, 4, (SELECT dept_id FROM employee WHERE id = 4), 92.00, 88.00, 66.80, 82.60, 15.80, 0)",
        "(303, 108, 8, (SELECT dept_id FROM employee WHERE id = 8), 95.00, 90.00, 70.20, 85.90, 15.70, 0)",
        "(304, 102, 2, (SELECT dept_id FROM employee WHERE id = 2), 88.00, 82.00, 64.50, 78.30, 13.80, 1)",
    ]

    lines = [
        "-- 自动生成：mock/generator/gen_training.py（请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "INSERT IGNORE INTO `course_category` (`id`,`parent_id`,`category_name`,`sort_no`) VALUES",
        ",\n".join(f"  {r}" for r in category_rows) + ";",
        "",
        "INSERT IGNORE INTO `course` (`id`,`category_id`,`course_name`,`course_type`,`skill_ids`,"
        "`applicable_pos`,`difficulty`,`duration_hours`,`provider`,`outline`) VALUES",
        ",\n".join(f"  {r}" for r in course_rows) + ";",
        "",
        "DELETE FROM `training_effect`;",
        "DELETE FROM `learning_task`;",
        "DELETE FROM `learning_path_instance`;",
        "DELETE FROM `learning_path_node`;",
        "DELETE FROM `learning_path_template`;",
        "",
        "INSERT INTO `learning_path_template` (`id`,`template_name`,`target_position_id`,"
        "`applicable_level`,`total_hours`,`description`,`status`) VALUES",
        ",\n".join(f"  {r}" for r in template_rows) + ";",
        "",
        "INSERT INTO `learning_path_node` (`id`,`template_id`,`stage_no`,`stage_name`,`course_id`,"
        "`seq_no`,`pre_node_ids`,`required_flag`,`target_skills`) VALUES",
        ",\n".join(f"  {r}" for r in node_rows) + ";",
        "",
        "-- 演示学习路径：覆盖 status 1 进行中 / 2 已完成 / 3 已终止",
        "INSERT INTO `learning_path_instance` (`id`,`template_id`,`employee_id`,`dept_id`,"
        "`target_position`,`gap_skills`,`start_date`,`end_date`,`progress`,`status`,`generated_by`) VALUES",
        ",\n".join(f"  {r}" for r in instance_rows) + ";",
        "",
        "INSERT INTO `learning_task` (`id`,`instance_id`,`node_id`,`course_id`,`stage_no`,`seq_no`,"
        "`task_status`,`score`,`finish_time`,`deleted`,`create_time`,`update_time`) VALUES",
        ",\n".join(f"  {r}" for r in task_rows) + ";",
        "",
        "INSERT INTO `training_effect` (`id`,`instance_id`,`employee_id`,`dept_id`,`join_rate`,"
        "`pass_rate`,`score_before`,`score_after`,`improve_value`,`simulate_flag`) VALUES",
        ",\n".join(f"  {r}" for r in effect_rows) + ";",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: courses={len(course_rows)} templates={len(template_rows)} "
          f"nodes={len(node_rows)} instances={len(instance_rows)} tasks={len(task_rows)} effects={len(effect_rows)}")


if __name__ == "__main__":
    main()
