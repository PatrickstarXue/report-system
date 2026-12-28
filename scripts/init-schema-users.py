#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
P6(E-7)：从环境变量渲染达梦建用户 SQL（不再在仓库 SQL 中写死明文/默认口令）。

用法：
  set/export RS_SYS_PASSWORD / RS_META_PASSWORD / RS_DATA_PASSWORD /
         RS_WF_PASSWORD / RS_PORTAL_PASSWORD
  python scripts/init-schema-users.py                # 输出到标准输出
  python scripts/init-schema-users.py --out /tmp/00_schema_users.sql

要求：5 个口令变量全部提供，长度 >= 12 且包含大写、小写、数字、特殊字符；
生成文件含明文口令，执行后请立即删除，禁止提交版本库。
"""
import argparse
import os
import re
import sys

USERS = [
    ("RS_SYS", "RS_SYS_PASSWORD", "综合报送-系统管理服务"),
    ("RS_META", "RS_META_PASSWORD", "综合报送-元数据服务"),
    ("RS_DATA", "RS_DATA_PASSWORD", "综合报送-报表数据服务"),
    ("RS_WF", "RS_WF_PASSWORD", "综合报送-审批流服务"),
    ("RS_PORTAL", "RS_PORTAL_PASSWORD", "综合报送-门户服务"),
]


def validate(name, pwd):
    if not pwd or len(pwd) < 12:
        return f"{name} 未设置或长度不足 12 位"
    if not (re.search(r"[A-Z]", pwd) and re.search(r"[a-z]", pwd)
            and re.search(r"[0-9]", pwd) and re.search(r"[^A-Za-z0-9]", pwd)):
        return f"{name} 需同时包含大写、小写、数字、特殊字符"
    if '"' in pwd or "\n" in pwd:
        return f"{name} 不能包含双引号或换行"
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", help="输出 SQL 文件路径（默认打印到标准输出）")
    args = ap.parse_args()

    errors = []
    values = {}
    for user, env, _ in USERS:
        pwd = os.environ.get(env, "")
        err = validate(env, pwd)
        if err:
            errors.append(err)
        values[user] = pwd
    if errors:
        print("参数校验失败：", file=sys.stderr)
        for e in errors:
            print("  - " + e, file=sys.stderr)
        return 2

    lines = [
        "-- 由 scripts/init-schema-users.py 生成；含明文口令，执行后立即删除",
        "-- 执行者：DBA（SYSDBA）",
    ]
    for user, env, comment in USERS:
        lines += [
            f'CREATE USER {user} IDENTIFIED BY "{values[user]}";',
            f"GRANT RESOURCE TO {user};",
            f"GRANT VTI TO {user};",
            f"GRANT PUBLIC TO {user};",
            f"COMMENT ON USER {user} IS '{comment}';",
            "",
        ]
    lines += [
        "-- 迁移期兼容：老 schema 保留 30 天，到期后 DBA 手工执行 DROP USER RSFITOPR CASCADE;",
        "",
    ]
    sql = "\n".join(lines)
    if args.out:
        with open(args.out, "w", encoding="utf-8") as f:
            f.write(sql)
        try:
            os.chmod(args.out, 0o600)
        except OSError:
            pass
        print(f"已生成 {args.out}（含明文口令，执行后请删除）", file=sys.stderr)
    else:
        sys.stdout.write(sql)
    return 0


if __name__ == "__main__":
    sys.exit(main())
