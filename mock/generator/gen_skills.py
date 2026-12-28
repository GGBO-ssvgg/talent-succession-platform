"""生成技能树与员工技能演示数据（确定性）。

输出：sql/seed/20-demo-skills.sql
依赖：employee 表已导入（dept_id 通过 UPDATE JOIN 回填）

用法：python mock/generator/gen_skills.py
"""

import random
from pathlib import Path

SEED = 2027
EMPLOYEE_COUNT = 500
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "20-demo-skills.sql"

random.seed(SEED)

CATEGORIES = [
    ("技术类", ["Java", "Spring Boot", "MySQL", "Redis", "微服务架构", "Vue3", "TypeScript",
             "Python", "数据分析", "机器学习", "Docker", "Kubernetes"]),
    ("产品类", ["需求分析", "原型设计", "用户研究", "数据驱动决策", "竞品分析", "产品规划"]),
    ("管理类", ["团队管理", "目标管理", "跨部门协作", "绩效面谈", "人才盘点", "项目管理"]),
    ("销售类", ["客户开发", "商务谈判", "渠道管理", "招投标", "大客户维护"]),
    ("市场类", ["品牌策划", "内容运营", "活动执行", "广告投放", "市场调研"]),
    ("职能类", ["招聘面试", "薪酬核算", "劳动关系", "财务分析", "预算管理", "法务合规"]),
    ("数据类", ["SQL 查询", "指标体系设计", "报表可视化", "A/B 测试", "数据建模"]),
    ("通用类", ["沟通表达", "公文写作", "Excel 高级应用", "PPT 呈现", "时间管理"]),
]

CORE_SKILLS = {"Java", "Spring Boot", "MySQL", "团队管理", "客户开发", "指标体系设计", "沟通表达"}


def main():
    category_rows = []
    skill_rows = []
    skill_ids = []
    sid = 0
    for cid, (cat_name, skills) in enumerate(CATEGORIES, start=1):
        category_rows.append(f"({cid}, 0, '{cat_name}', {cid * 10})")
        for skill in skills:
            sid += 1
            skill_ids.append(sid)
            is_core = 1 if skill in CORE_SKILLS else 0
            skill_rows.append(f"({sid}, {cid}, '{skill}', '掌握{skill}相关能力', {is_core})")

    employee_skill_rows = []
    for eid in range(1, EMPLOYEE_COUNT + 1):
        count = random.randint(3, 7)
        picked = random.sample(skill_ids, count)
        for skill_id in picked:
            level = random.choices([1, 2, 3, 4, 5], weights=[3, 12, 35, 35, 15], k=1)[0]
            months = random.randint(3, 96)
            cert = 1 if random.random() < 0.18 else 0
            employee_skill_rows.append(f"({eid}, 0, {skill_id}, {level}, {months}, {cert})")

    lines = [
        "-- 自动生成：mock/generator/gen_skills.py（种子 2027，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "INSERT IGNORE INTO `skill_category` (`id`,`parent_id`,`category_name`,`sort_no`) VALUES",
        ",\n".join(f"  {r}" for r in category_rows) + ";",
        "",
        "INSERT IGNORE INTO `skill` (`id`,`category_id`,`skill_name`,`skill_desc`,`is_core`) VALUES",
        ",\n".join(f"  {r}" for r in skill_rows) + ";",
        "",
        "INSERT IGNORE INTO `employee_skill` (`employee_id`,`dept_id`,`skill_id`,`skill_level`,"
        "`mastery_months`,`cert_flag`) VALUES",
        ",\n".join(f"  {r}" for r in employee_skill_rows) + ";",
        "",
        "-- 回填部门，保证行级隔离依据与员工一致",
        "UPDATE `employee_skill` es JOIN `employee` e ON e.id = es.employee_id SET es.dept_id = e.dept_id;",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: categories={len(category_rows)} skills={len(skill_rows)} emp_skills={len(employee_skill_rows)}")


if __name__ == "__main__":
    main()
