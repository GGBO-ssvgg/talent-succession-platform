"""生成组织与员工演示数据（确定性）。

输出：sql/seed/10-demo-org.sql
固定随机种子，任何人执行结果一致；不含任何真实个人信息。

用法：python mock/generator/gen_org.py
"""

import random
from datetime import date, timedelta
from pathlib import Path

SEED = 2026
TODAY = date(2026, 10, 18)
EMPLOYEE_COUNT = 500
OUT = Path(__file__).resolve().parents[2] / "sql" / "seed" / "10-demo-org.sql"

random.seed(SEED)

DEPARTMENTS = [
    # (code, name, weight)
    ("GM", "总经办", 2),
    ("RD", "研发中心", 26),
    ("PD", "产品部", 8),
    ("MK", "市场部", 9),
    ("SL", "销售部", 16),
    ("HR", "人力资源部", 5),
    ("FI", "财务部", 5),
    ("CS", "客户成功部", 9),
    ("SC", "供应链部", 7),
    ("LG", "法务部", 3),
    ("DI", "数据智能部", 7),
    ("AD", "行政部", 3),
]

POSITIONS_BY_DEPT = {
    "GM": [("总经理", "M4", 1), ("总裁办专员", "P4", 0)],
    "RD": [("研发总监", "M3", 1), ("技术经理", "M2", 1), ("高级开发工程师", "P6", 1),
           ("开发工程师", "P5", 0), ("测试工程师", "P4", 0)],
    "PD": [("产品总监", "M3", 1), ("高级产品经理", "P6", 0), ("产品经理", "P5", 0)],
    "MK": [("市场总监", "M3", 1), ("品牌经理", "P5", 0), ("市场专员", "P3", 0)],
    "SL": [("销售总监", "M3", 1), ("大区经理", "M2", 1), ("销售经理", "P6", 0), ("销售代表", "P4", 0)],
    "HR": [("人力资源总监", "M3", 1), ("招聘经理", "P6", 0), ("HRBP", "P5", 0)],
    "FI": [("财务总监", "M3", 1), ("财务经理", "P6", 0), ("会计", "P4", 0)],
    "CS": [("客户成功总监", "M3", 1), ("客户成功经理", "P6", 0), ("实施顾问", "P5", 0)],
    "SC": [("供应链总监", "M3", 1), ("采购经理", "P6", 0), ("供应链专员", "P4", 0)],
    "LG": [("法务总监", "M3", 1), ("法务专员", "P5", 0)],
    "DI": [("数据总监", "M3", 1), ("算法工程师", "P6", 1), ("数据分析师", "P5", 0)],
    "AD": [("行政经理", "P6", 0), ("行政专员", "P3", 1)],
}

SURNAMES = "王李张刘陈杨黄赵吴周徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾肖田董袁潘蒋蔡余杜叶程苏魏吕丁任沈姚卢姜崔钟谭陆汪范金石廖贾夏韦付方白邹孟熊秦邱江尹薛闫段雷侯龙史陶黎贺顾毛郝龚邵万钱严覃武戴莫孔向汤"
GIVEN = ["伟", "芳", "娜", "秀英", "敏", "静", "丽", "强", "磊", "洋", "艳", "勇", "军", "杰", "娟",
         "涛", "明", "超", "秀兰", "霞", "平", "刚", "桂英", "文", "鹏", "辉", "雪", "婷", "晨", "浩",
         "宇", "欣", "佳", "悦", "睿", "昊", "楠", "琳", "璇", "泽"]
EDUCATIONS = [("本科", 52), ("硕士", 30), ("专科", 14), ("博士", 4)]


def pick_weighted(items, weights):
    return random.choices(items, weights=weights, k=1)[0]


def sql_escape(s: str) -> str:
    return s.replace("\\", "\\\\").replace("'", "''")


def main():
    dept_rows = []
    dept_ids = {}
    for idx, (code, name, _) in enumerate(DEPARTMENTS, start=1):
        dept_ids[code] = idx
        dept_rows.append(f"({idx}, 0, '{code}', '{name}', {idx * 10}, 1)")

    position_rows = []
    position_ids_by_dept = {}
    pid = 0
    for code, name, _ in DEPARTMENTS:
        for pos_name, level, is_key in POSITIONS_BY_DEPT[code]:
            pid += 1
            position_rows.append(
                f"({pid}, 'P{pid:03d}', '{pos_name}', {dept_ids[code]}, '{level}', {is_key}, "
                f"{random.randint(2, 8)}, '负责{pos_name}相关工作', 1)"
            )
            position_ids_by_dept.setdefault(code, []).append(pid)

    dept_codes = [c for c, _, _ in DEPARTMENTS]
    dept_weights = [w for _, _, w in DEPARTMENTS]
    edu_names = [e for e, _ in EDUCATIONS]
    edu_weights = [w for _, w in EDUCATIONS]

    employee_rows = []
    for eid in range(1, EMPLOYEE_COUNT + 1):
        if eid == 1:
            dcode = "RD"
        elif eid == 2:
            dcode = "RD"
        else:
            dcode = pick_weighted(dept_codes, dept_weights)

        pos_id = random.choice(position_ids_by_dept[dcode])
        surname = random.choice(SURNAMES)
        given = random.choice(GIVEN)
        if random.random() < 0.25:
            given += random.choice(GIVEN)
        name = surname + given
        gender = 1 if random.random() < 0.55 else 2

        hire = TODAY - timedelta(days=random.randint(30, 4300))
        years = round((TODAY - hire).days / 365, 1)
        edu = pick_weighted(edu_names, edu_weights)
        status = random.choices([1, 2, 3], weights=[90, 6, 4], k=1)[0]

        # 离职日期：status=3 时按工号确定性回溯 0~59 个月，保证 2022~2026 各年都有离职样本；
        # 不调用 random，避免改变后续员工的随机流，保证其余数据与既有种子一致。
        leave = "NULL"
        if status == 3:
            leave_day = TODAY - timedelta(days=(eid % 60) * 30 + 15)
            if leave_day <= hire:
                leave_day = min(hire + timedelta(days=60), TODAY - timedelta(days=1))
            leave = f"'{leave_day}'"

        phone = f"1{random.choice('3578')}{random.randint(0, 9)}{random.randint(10000000, 99999999)}"
        email = f"emp{eid:04d}@example.com"
        birth = date(hire.year - random.randint(22, 38), random.randint(1, 12), random.randint(1, 28))

        employee_rows.append(
            f"({eid}, 'E{eid:04d}', '{sql_escape(name)}', {gender}, '{birth}', {dept_ids[dcode]}, {pos_id}, "
            f"'{hire}', {leave}, '{edu}', {years}, '{phone}', '{email}', {status}, NULL)"
        )

    lines = [
        "-- 自动生成：mock/generator/gen_org.py（种子 2026，请勿手工修改）",
        "SET NAMES utf8mb4;",
        "",
        "INSERT IGNORE INTO `department` (`id`,`parent_id`,`dept_code`,`dept_name`,`sort_no`,`status`) VALUES",
        ",\n".join(f"  {r}" for r in dept_rows) + ";",
        "",
        "INSERT IGNORE INTO `position` (`id`,`position_code`,`position_name`,`dept_id`,`position_level`,"
        "`is_key`,`headcount`,`description`,`status`) VALUES",
        ",\n".join(f"  {r}" for r in position_rows) + ";",
        "",
        "INSERT IGNORE INTO `employee` (`id`,`employee_no`,`name`,`gender`,`birth_date`,`dept_id`,`position_id`,"
        "`hire_date`,`leave_date`,`education`,`work_years`,`phone`,`email`,`status`,`remark`) VALUES",
        ",\n".join(f"  {r}" for r in employee_rows) + ";",
        "",
        "-- 演示账号绑定到真实员工，便于验证数据范围",
        "UPDATE `sys_user` SET `dept_id` = 2, `employee_id` = 1, `real_name` = '研发总监-王' WHERE `username` = 'manager';",
        "UPDATE `sys_user` SET `dept_id` = 2, `employee_id` = 2, `real_name` = '研发工程师-李' WHERE `username` = 'staff';",
        "",
    ]

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"generated {OUT} : depts={len(dept_rows)} positions={len(position_rows)} employees={len(employee_rows)}")


if __name__ == "__main__":
    main()
