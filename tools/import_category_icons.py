#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把 docs/app_icons/icons 里的分类图标按「支出 / 入账 / 不计入收支」分组导入。

同名分类（如「还款」）在三个组里有不同图标，必须按分组分别导入，
不能只按名字去重。默认分类和类型以 OptionSeeds 的云表映射为准，
素材目录只提供图片，不再追加新分类。

用法：python tools/import_category_icons.py
"""

import pathlib
import re
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "docs" / "app_icons" / "icons"
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable"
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
    / "CategoryIconAssets.kt"
)

GROUPS = ["支出", "入账", "不计入收支"]

HEADER = """package com.fengfeng.notebook.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fengfeng.notebook.R

/**
 * 分类图标（按支出 / 入账 / 不计入收支分组）。
 * 没有对应素材、或用户新增的分类统一使用「其他」图标。
 */
@DrawableRes
fun categoryIconRes(
    name: String,
    selected: Boolean = false,
    usage: String = "",
    iconKey: String = "",
): Int {
    val effectiveName = iconKey.ifBlank { name }
    val group = when (usage) {
        "入账", "收入" -> "入账"
        "不计入", "不计入收支", "通用" -> "不计入收支"
        else -> "支出"
    }
    return when ("$group|$effectiveName") {
"""

FOOTER = """        else -> if (selected) R.drawable.ic_cat_other_on else R.drawable.ic_cat_other_off
    }
}

/** 直接绘制分类图标；tint 传 Color.Unspecified 保留 PNG 原色 */
@Composable
fun CategoryIcon(
    name: String,
    selected: Boolean = false,
    usage: String = "",
    iconKey: String = "",
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Icon(
        painter = painterResource(categoryIconRes(name, selected, usage, iconKey)),
        contentDescription = null,
        modifier = modifier,
        tint = tint,
    )
}
"""


def read_cloud_rows():
    text = SEEDS.read_text(encoding="utf-8")
    block = text.split("LEDGER_CATEGORY_ROWS", 1)[1].split("LEDGER_CATEGORIES", 1)[0]
    pattern = r'Triple\("([^"]+)", "([^"]+)", (\d+)\)'
    return [(name, usage, int(sort)) for name, usage, sort in re.findall(pattern, block)]


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    rows = []
    candidates = {group: [] for group in GROUPS}

    # 先清理上一版生成的资源（兼容旧两位编号），再复制本轮素材
    for pattern in ("ic_g[0-9]_[0-9][0-9]_*.png", "ic_g[0-9]_[0-9][0-9][0-9][0-9]_*.png"):
        for old in OUT.glob(pattern):
            old.unlink()

    cloud_rows = read_cloud_rows()
    sort_by_key = {(usage, name): sort for name, usage, sort in cloud_rows}

    for group_index, group in enumerate(GROUPS):
        folder = SRC / group
        if not folder.exists():
            continue

        icon_names = []
        for off in folder.glob("*-未选中.png"):
            name = off.name.replace("-未选中.png", "")
            if not (folder / f"{name}-选中.png").exists():
                continue
            icon_names.append(name)

        # 云表有的按排序号，云表没有的（新图标）排在同组末尾
        icon_names.sort(key=lambda name: (sort_by_key.get((group, name), 9999), name))
        candidates[group] = icon_names

        for name in icon_names:
            off = folder / f"{name}-未选中.png"
            on = folder / f"{name}-选中.png"
            sort = sort_by_key.get((group, name), 1000 + len(rows))
            stem = f"ic_g{group_index}_{sort:04d}"
            shutil.copyfile(off, OUT / f"{stem}_off.png")
            shutil.copyfile(on, OUT / f"{stem}_on.png")
            escaped = name.replace("\\", "\\\\").replace('"', '\\"')
            rows.append(
                f'        "{group}|{escaped}" -> if (selected) '
                f"R.drawable.{stem}_on else R.drawable.{stem}_off\n"
            )

    # 云表分类没有素材的，显式映射到「其他」图标
    for name, usage, _ in cloud_rows:
        escaped = name.replace("\\", "\\\\").replace('"', '\\"')
        key = f"{usage}|{name}"
        if not any(f'"{key}" ->' in row for row in rows):
            rows.append(
                f'        "{key}" -> if (selected) '
                "R.drawable.ic_cat_other_on "
                "else R.drawable.ic_cat_other_off\n"
            )

    # 「其他」默认图标（取支出组）
    shutil.copyfile(SRC / "支出" / "其他-未选中.png", OUT / "ic_cat_other_off.png")
    shutil.copyfile(SRC / "支出" / "其他-选中.png", OUT / "ic_cat_other_on.png")

    candidate_lines = "\n/** 图标候选顺序：云表排序号优先，新增图标排在后面 */\nval CATEGORY_ICON_CANDIDATES = mapOf(\n"
    for group in GROUPS:
        values = ", ".join(f'"{n}"' for n in candidates[group])
        candidate_lines += f'    "{group}" to listOf({values}),\n'
    candidate_lines += ")\n"

    KT.write_text(HEADER + "".join(rows) + FOOTER + candidate_lines, encoding="utf-8")

    print(f"✅ 导入 {len(rows)} 条分类图标映射 -> {KT.name}")


if __name__ == "__main__":
    main()
