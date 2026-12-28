"""生成关键岗位与岗位胜任力（确定性）。

输出：sql/seed/50-demo-succession.sql
关键岗位来自 gen_org.py 中 is_key=1 的岗位；胜任力按岗位所属专业域选取，
保证候选人的技能匹配度有区分度（不会全是 0 分）。

用法：python mock/generator/gen_succession.py
"""

import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_org import DEPARTMENTS, POSITIONS_BY_DEPT  # noqa: E402
from gen_skills import CATEGORIES as SKILL_CATEGORIES  # noqa: E402

SEED = 2030
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "50-demo-succession.sql"

random.seed(SEED)


def skill_id_map():
    mapping = {}
    sid = 0
    for _, skills in SKILL_CATEGORIES:
        for name in skills:
            sid += 1
            mapping[name] = sid
    return mapping


SKILL_ID = skill_id_map()

DOMAIN_SKILLS = {
    "general": ["团队管理", "目标管理", "跨部门协作", "沟通表达", "项目管理"],
    "rd": ["Java", "Spring Boot", "MySQL", "微服务架构", "Python"],
    "product": ["需求分析", "原型设计", "产品规划", "数据驱动决策"],
    "sales": ["客户开发", "商务谈判", "渠道管理", "大客户维护"],
    "market": ["品牌策划", "内容运营", "广告投放", "市场调研"],
    "hr": ["招聘面试", "绩效面谈", "人才盘点", "薪酬核算"],
    "finance": ["财务分析", "预算管理", "数据建模"],
    "cs": ["客户开发", "沟通表达", "项目管理", "需求分析"],
    "supply": ["商务谈判", "项目管理", "预算管理"],
    "legal": ["法务合规", "公文写作", "沟通表达"],
    "data": ["数据分析", "指标体系设计", "数据建模", "SQL 查询"],
}


def domain_of(position_name: str) -> str:
    if any(k in position_name for k in ("总经理", "总监", "经理")):
        base = "general"
    else:
        base = None
    if any(k in position_name for k in ("研发", "技术", "算法", "开发")):
        return "rd"
    if "产品" in position_name:
        return "product"
    if "销售" in position_name or "大区" in position_name:
        return "sales"
    if "市场" in position_name or "品牌" in position_name:
        return "market"
    if "人力" in position_name or "HR" in position_name:
        return "hr"
    if "财务" in position_name:
        return "finance"
    if "客户" in position_name:
        return "cs"
    if "供应链" in position_name or "采购" in position_name:
        return "supply"
    if "法务" in position_name:
        return "legal"
    if "数据" in position_name:
        return "data"
    return base or "general"


def main():
    dept_id = {code: idx for idx, (code, _, _) in enumerate(DEPARTMENTS, start=1)}

    key_rows = []
    competency_rows = []
    pid = 0
    kid = 0
    comp_id = 0

    for code, _, _ in DEPARTMENTS:
        for name, level, is_key in POSITIONS_BY_DEPT[code]:
            pid += 1
            if not is_key:
                continue
            kid += 1
            # 关键度：总监/总经理=高(3)，P3/P4 支撑岗=低(1)，其余=中(2)
            if name.endswith("总监") or name == "总经理":
                critical = 3
            elif level in ("P3", "P4"):
                critical = 1
            else:
                critical = 2
            key_rows.append(
                f"({kid}, {pid}, {dept_id[code]}, {critical}, "
                f"'{name}空缺将直接影响该条线业务连续性', 2, 1)"
            )

            domain = domain_of(name)
            pool = list(DOMAIN_SKILLS[domain])
            if domain != "general":
                pool.append(random.choice(DOMAIN_SKILLS["general"]))
            chosen = random.sample(pool, min(4, len(pool)))
            for skill_name in chosen:
                comp_id += 1
                competency_rows.append(
                    f"({comp_id}, {pid}, {SKILL_ID[skill_name]}, {random.choice([3, 4])}, 25.00)"
                )

    lines = [
        "-- 自动生成：mock/generator/gen_succession.py（种子 2030，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "-- 重置关键岗位相关数据，保证可重复导入",
        "DELETE FROM `succession_candidate`;",
        "DELETE FROM `position_risk`;",
        "DELETE FROM `position_competency`;",
        "DELETE FROM `key_position`;",
        "",
        "INSERT INTO `key_position` (`id`,`position_id`,`dept_id`,`critical_level`,"
        "`impact_desc`,`min_reserve`,`status`) VALUES",
        ",\n".join(f"  {r}" for r in key_rows) + ";",
        "",
        "INSERT INTO `position_competency` (`id`,`position_id`,`skill_id`,`required_level`,"
        "`weight`) VALUES",
        ",\n".join(f"  {r}" for r in competency_rows) + ";",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT}: key_positions={len(key_rows)} competencies={len(competency_rows)}")


if __name__ == "__main__":
    main()
