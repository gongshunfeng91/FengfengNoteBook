#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
核对飞书多维表格的真实结构（字段名 + 类型）。

用法：
    python tools/check_tables.py            # 只检查
    python tools/check_tables.py --create   # 业务表缺字段时自动补建（选项表总是补）

配置读 tools/config.json（与 gen_config.py 同一份）。
字段清单与 App 的 sync/TableChecker.kt 保持一致，改字段时两边都要改。
"""

import argparse
import json
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONFIG = ROOT / "tools" / "config.json"

BASE = "https://open.feishu.cn"

# 飞书字段类型
TEXT, NUMBER, SELECT, DATE, ATTACHMENT = 1, 2, 3, 5, 17

TYPE_NAMES = {
    1: "文本", 2: "数字", 3: "单选", 4: "多选", 5: "日期",
    7: "复选框", 11: "人员", 13: "电话", 15: "超链接", 17: "附件", 1005: "自动编号",
}

# 表 → (配置键, 期望字段 [(名称, 类型)])
TABLES = [
    ("记账簿", "ledger_table_id", [
        ("日期", DATE), ("收支", SELECT), ("金额", NUMBER), ("分类", SELECT),
        ("明细", TEXT), ("支付方式", SELECT), ("备注", TEXT),
        ("唯一ID", TEXT), ("更新时间", NUMBER),
    ]),
    ("运动记录表", "exercise_table_id", [
        ("日期", DATE), ("类型", SELECT), ("时长(分钟)", NUMBER), ("体重(KG)", NUMBER),
        ("距离(公里)", NUMBER), ("消耗(千卡)", NUMBER), ("备注", TEXT),
        ("唯一ID", TEXT), ("更新时间", NUMBER),
    ]),
    ("人情往来表", "social_gift_table_id", [
        ("日期", DATE), ("对方", TEXT), ("方向", SELECT), ("金额", NUMBER),
        ("事由", TEXT), ("礼物", TEXT), ("备注", TEXT),
        ("唯一ID", TEXT), ("更新时间", NUMBER),
    ]),
    ("钓鱼日记", "fish_table_id", [
        ("日期", DATE), ("种类", SELECT), ("斤数", NUMBER), ("图片", ATTACHMENT),
        ("视频", ATTACHMENT), ("最低气温", NUMBER), ("最高气温", NUMBER),
        ("天气", TEXT), ("地点", TEXT), ("备注", TEXT),
        ("唯一ID", TEXT), ("更新时间", NUMBER),
    ]),
    ("生日表", "birthday_table_id", [
        ("姓名", TEXT), ("生日类型", SELECT), ("出生日期", DATE),
        ("今年生日", DATE), ("今年公历生日", DATE), ("是否已更新", SELECT),
        ("身份证号码", TEXT), ("地址", TEXT), ("手机号码", TEXT), ("年龄", NUMBER),
        ("备注", TEXT), ("唯一ID", TEXT), ("更新时间", NUMBER),
    ]),
    # 三张选项表：第一列「序号」忽略，后两列由 App 维护
    ("记账分类", "ledger_category_table_id", [("名称", TEXT), ("排序号", NUMBER), ("类型", SELECT)]),
    ("运动类型", "exercise_type_table_id", [("名称", TEXT), ("排序号", NUMBER), ("类型", SELECT)]),
    ("鱼的种类", "fish_species_table_id", [("名称", TEXT), ("排序号", NUMBER), ("类型", SELECT)]),
]

OPTION_KEYS = {"ledger_category_table_id", "exercise_type_table_id", "fish_species_table_id"}


def api(method: str, path: str, token: str = "", body: dict | None = None, query: dict | None = None):
    url = BASE + path
    if query:
        url += "?" + urllib.parse.urlencode(query)
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", f"Bearer {token}")
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        return {"code": -1, "msg": f"HTTP {e.code}: {e.read().decode(errors='ignore')}"}
    except Exception as e:  # noqa: BLE001
        return {"code": -1, "msg": str(e)}


def tenant_token(cfg) -> str:
    resp = api("POST", "/open-apis/auth/v3/tenant_access_token/internal", body={
        "app_id": cfg["app_id"],
        "app_secret": cfg["app_secret"],
    })
    if resp.get("code") != 0:
        raise SystemExit(f"取 tenant_access_token 失败：{resp.get('code')} {resp.get('msg')}")
    return resp["tenant_access_token"]


def list_fields(token: str, app_token: str, table_id: str):
    out, page_token, page = [], None, 0
    while page < 10:
        q = {"page_size": 200}
        if page_token:
            q["page_token"] = page_token
        resp = api(
            "GET",
            f"/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields",
            token, query=q,
        )
        if resp.get("code") != 0:
            return None, resp
        data = resp.get("data") or {}
        out.extend(data.get("items") or [])
        page_token = data.get("page_token")
        if not data.get("has_more"):
            break
        page += 1
    return out, None


def create_field(token: str, app_token: str, table_id: str, name: str, ftype: int):
    body = {"field_name": name, "type": ftype}
    if ftype == SELECT:
        body["property"] = {"options": []}
    return api(
        "POST",
        f"/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields",
        token, body=body,
    )


def main() -> int:
    # Windows 控制台默认 GBK，打印中文/符号会炸
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:  # noqa: BLE001
        pass

    ap = argparse.ArgumentParser()
    ap.add_argument("--create", action="store_true", help="缺字段时自动补建")
    args = ap.parse_args()

    cfg = json.load(open(CONFIG, encoding="utf-8-sig"))
    app_token = cfg["app_token"]
    token = tenant_token(cfg)

    problems = 0

    for label, key, expected in TABLES:
        table_id = cfg.get(key, "").strip()
        print(f"\n=== {label}  {table_id or '(未配置)'}")
        if not table_id:
            print("  跳过：配置里没有 table_id")
            problems += 1
            continue

        fields, err = list_fields(token, app_token, table_id)
        if err is not None:
            print(f"  ❌ 读取失败：code={err.get('code')} msg={err.get('msg')}")
            problems += 1
            continue

        by_name = {f["field_name"]: f for f in fields}
        print("  现有：" + "、".join(f"{f['field_name']}({TYPE_NAMES.get(f['type'], f['type'])})" for f in fields))

        missing = []
        for name, ftype in expected:
            field = by_name.get(name)
            if field is None:
                missing.append((name, ftype))
                continue
            if field["type"] != ftype:
                print(f"  ⚠ 类型不符：{name} 实际 {TYPE_NAMES.get(field['type'], field['type'])}，"
                      f"应为 {TYPE_NAMES.get(ftype, ftype)}")
                problems += 1

        is_option = key in OPTION_KEYS
        for name, ftype in missing:
            if args.create or is_option:
                resp = create_field(token, app_token, table_id, name, ftype)
                if resp.get("code") == 0:
                    print(f"  ➕ 已补建：{name}（{TYPE_NAMES.get(ftype, ftype)}）")
                else:
                    if resp.get("code") in (91402, 91403) or "403" in str(resp.get("msg")):
                        print("  ❌ 应用没有该多维表格的编辑权限（91403 Forbidden）")
                        print("     飞书表格 → 右上角 … → 更多 → 添加文档应用 → 选本应用 → 设为「可编辑」")
                        problems += 1
                        break
                    print(f"  ❌ 补建 {name} 失败：{resp.get('code')} {resp.get('msg')}")
                    problems += 1
            else:
                print(f"  ❌ 缺字段：{name}（{TYPE_NAMES.get(ftype, ftype)}）")
                problems += 1

    print()
    if problems == 0:
        print("✅ 结构检查通过")
        return 0
    print(f"发现 {problems} 处问题；业务表加 --create 可自动补建缺字段")
    return 1


if __name__ == "__main__":
    sys.exit(main())
