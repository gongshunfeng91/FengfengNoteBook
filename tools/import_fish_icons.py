#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
导入鱼种图标并生成 Kotlin 映射。

素材目录优先：docs/app_icons/fish（也兼容 docs/app_icons/钓鱼、fishing）。
命名：<鱼种>-未选中.png / <鱼种>-选中.png。
没有素材时，所有鱼种继续使用底部菜单的钓鱼图标。

用法：python tools/import_fish_icons.py
"""

import pathlib
import re
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
BASE = ROOT / "docs" / "app_icons"
SOURCE_DIRS = [BASE / "fish", BASE / "钓鱼", BASE / "fishing"]
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
KT = (
    ROOT
    / "app"
    / "src"
    / "main"
    / "java"
    / "com"
    / "fengfeng"
    / "notebook"
    / "ui"
    / "common"
    / "FishIconAssets.kt"
)
SEEDS = (
    ROOT
    / "app"
    / "src"
    / "main"
    / "java"
    / "com"
    / "fengfeng"
    / "notebook"
    / "data"
    / "db"
    / "OptionSeeds.kt"
)

HEADER = """package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/** 鱼种图标。没有素材时使用底部菜单的钓鱼图标。 */
@DrawableRes
fun fishIconRes(
    name: String,
    selected: Boolean = false,
    iconKey: String = "",
): Int {
    val key = iconKey.ifBlank { name }
    return when (key) {
"""

FOOTER = """        else -> R.drawable.ic_menu_fishing_on
    }
}
"""

COMPOSABLE = """
/** 直接绘制鱼种图标，保留 PNG 原色 */
@Composable
fun FishIcon(
    name: String = "",
    selected: Boolean = false,
    iconKey: String = "",
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(fishIconRes(name, selected, iconKey)),
        contentDescription = null,
        modifier = modifier,
        tint = Color.Unspecified,
    )
}
"""


def read_cloud_order():
    text = SEEDS.read_text(encoding="utf-8")
    block = text.split("FISH_SPECIES", 1)[1].split(")", 1)[0]
    return re.findall(r'"([^"]+)"', block)


def main():
    OUT.mkdir(parents=True, exist_ok=True)

    source = next((d for d in SOURCE_DIRS if d.exists()), None)
    rows = []
    names = []

    # 先清掉上一版生成资源，再复制本轮素材
    for old in OUT.glob("ic_fish_[0-9][0-9]_*.png"):
        old.unlink()

    if source is not None:
        cloud_order = read_cloud_order()
        rank = {name: index for index, name in enumerate(cloud_order)}
        icon_names = []
        for off in source.glob("*-未选中.png"):
            name = off.name.replace("-未选中.png", "")
            if (source / f"{name}-选中.png").exists():
                icon_names.append(name)
        icon_names.sort(key=lambda name: (rank.get(name, 9999), name))

        for name in icon_names:
            off = source / f"{name}-未选中.png"
            on = source / f"{name}-选中.png"
            stem = f"ic_fish_{len(rows):02d}"
            shutil.copyfile(off, OUT / f"{stem}_off.png")
            shutil.copyfile(on, OUT / f"{stem}_on.png")
            escaped = name.replace("\\", "\\\\").replace('"', '\\"')
            rows.append(
                f'        "{escaped}" -> if (selected) '
                f"R.drawable.{stem}_on else R.drawable.{stem}_off\n"
            )
            names.append(name)

    icon_names_block = "\n/** 可选鱼种图标名称（按云表排序号，没有素材的使用默认图标） */\nval FISH_ICON_NAMES: List<String> = listOf(\n"
    icon_names_block += '    "默认",\n'
    for name in names:
        escaped = name.replace("\\", "\\\\").replace('"', '\\"')
        icon_names_block += f'    "{escaped}",\n'
    icon_names_block += ")\n"

    KT.write_text(
        HEADER + "".join(rows) + FOOTER + icon_names_block + COMPOSABLE,
        encoding="utf-8",
    )
    print(
        f"✅ 导入 {len(rows)} 个鱼种图标 -> {KT.name}"
        if rows
        else f"✅ 暂无鱼种图标素材，使用菜单图标兜底 -> {KT.name}"
    )


if __name__ == "__main__":
    main()
