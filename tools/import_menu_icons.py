#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
导入底部菜单图标到 res/drawable-nodpi。

用法：python tools/import_menu_icons.py
"""

import pathlib
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "docs" / "app_icons" / "menu"
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"

NAMES = {
    "首页": "home",
    "记账": "ledger",
    "运动": "exercise",
    "人情": "social",
    "钓鱼": "fishing",
    "生日": "birthday",
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for chinese, english in NAMES.items():
        for state, suffix in (("未选中", "off"), ("选中", "on")):
            src = SRC / f"{chinese}-{state}.png"
            if not src.exists():
                print(f"⚠️ 缺少 {src.name}")
                continue
            dst = OUT / f"ic_menu_{english}_{suffix}.png"
            shutil.copyfile(src, dst)
            print(f"✅ {dst.name}")


if __name__ == "__main__":
    main()
