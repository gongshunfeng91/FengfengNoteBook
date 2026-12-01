#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""导入运动类型图标并生成 Kotlin 映射。

用法：python tools/import_sport_icons.py
"""

import pathlib
import re
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "docs" / "app_icons" / "sport"
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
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
    / "SportIconAssets.kt"
)

HEADER = """package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/** 运动类型图标；未匹配的类型使用「其他」。 */
@DrawableRes
fun sportIconRes(name: String, selected: Boolean = false): Int = when (name.trim()) {
"""

FOOTER = """    else -> if (selected) R.drawable.OTHER_ON else R.drawable.OTHER_OFF
}
"""


def read_cloud_order():
    text = SEEDS.read_text(encoding="utf-8")
    block = text.split("EXERCISE_TYPES", 1)[1].split(")", 1)[0]
    return re.findall(r'"([^"]+)"', block)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    rows = []
    other_res = "ic_sport_other"

    cloud_order = read_cloud_order()
    rank = {name: index for index, name in enumerate(cloud_order)}
    icon_names = []
    for off in SRC.glob("*-未选中.png"):
        name = off.name.replace("-未选中.png", "")
        if (SRC / f"{name}-选中.png").exists():
            icon_names.append(name)
    icon_names.sort(key=lambda name: (rank.get(name, 9999), name))

    for name in icon_names:
        off = SRC / f"{name}-未选中.png"
        on = SRC / f"{name}-选中.png"
        stem = f"ic_sport_{len(rows):02d}"
        shutil.copyfile(off, OUT / f"{stem}_off.png")
        shutil.copyfile(on, OUT / f"{stem}_on.png")
        escaped = name.replace("\\", "\\\\").replace('"', '\\"')
        rows.append(
            f'    "{escaped}" -> if (selected) '
            f"R.drawable.{stem}_on else R.drawable.{stem}_off\n"
        )
        if name == "其他":
            other_res = stem

    shutil.copyfile(SRC / "其他-选中.png", OUT / "ic_sport_other_on.png")
    shutil.copyfile(SRC / "其他-未选中.png", OUT / "ic_sport_other_off.png")

    footer = (
        FOOTER.replace("OTHER_ON", f"{other_res}_on")
        .replace("OTHER_OFF", f"{other_res}_off")
    )
    icon_names_block = "\n/** 可选的运动类型图标名称（按云表排序号） */\nval SPORT_ICON_NAMES: List<String> = listOf(\n"
    for name in icon_names:
        escaped = name.replace("\\", "\\\\").replace('"', '\\"')
        icon_names_block += f'    "{escaped}",\n'
    icon_names_block += ")\n"

    composable = """
/** 直接绘制运动类型图标，保留 PNG 原色 */
@Composable
fun SportIcon(
    name: String,
    selected: Boolean = false,
    iconKey: String = "",
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(sportIconRes(iconKey.ifBlank { name }, selected)),
        contentDescription = null,
        modifier = modifier,
        tint = Color.Unspecified,
    )
}
"""

    KT.write_text(
        HEADER + "".join(rows) + footer + icon_names_block + composable,
        encoding="utf-8",
    )
    print(f"✅ 导入 {len(rows)} 个运动类型图标 -> {KT.name}")


if __name__ == "__main__":
    main()
