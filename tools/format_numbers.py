#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把飞书多维表格里的小数字段统一显示为两位小数（formatter = 0.00）。

只处理金额/斤数/体重/距离/消耗/气温；整数性质的（时长、年龄、排序号）和
时间戳（更新时间）不动。

用法：python tools/format_numbers.py
"""

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_tables import api, tenant_token, list_fields  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
CONFIG = ROOT / "tools" / "config.json"

# 需要两位小数的字段名
DECIMAL_FIELDS = {
    "金额", "斤数", "体重(KG)", "距离(公里)", "消耗(千卡)", "最低气温", "最高气温",
}

TABLE_KEYS = [
    "ledger_table_id", "exercise_table_id", "social_gift_table_id",
    "birthday_table_id", "fish_table_id",
]


def main() -> int:
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:  # noqa: BLE001
        pass

    cfg = json.load(open(CONFIG, encoding="utf-8-sig"))
    app_token = cfg["app_token"]
    token = tenant_token(cfg)

    changed = 0
    for key in TABLE_KEYS:
        table_id = (cfg.get(key) or "").strip()
        if not table_id:
            continue

        fields, err = list_fields(token, app_token, table_id)
        if err is not None:
            print(f"❌ {key}: {err.get('msg')}")
            continue

        for field in fields:
            if field.get("type") != 2 or field["field_name"] not in DECIMAL_FIELDS:
                continue

            resp = api(
                "PUT",
                f"/open-apis/bitable/v1/apps/{app_token}/tables/{table_id}/fields/{field['field_id']}",
                token,
                body={
                    "field_name": field["field_name"],
                    "type": 2,
                    "property": {"formatter": "0.00"},
                },
            )
            if resp.get("code") == 0:
                print(f"✅ {field['field_name']} → 0.00")
                changed += 1
            else:
                print(f"❌ {field['field_name']}: {resp.get('code')} {resp.get('msg')}")

    print(f"\n共更新 {changed} 个字段")
    return 0


if __name__ == "__main__":
    sys.exit(main())
