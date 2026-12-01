#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
从 docs/app_icons/logo 生成锋锋记事簿启动图标。

素材：1080x1080 浅绿底 + 白色记事本（整图铺满，四角已是设计好的底色）。
产物：
  app/src/main/res/mipmap-*/ic_launcher.png        方形启动图标
  app/src/main/res/mipmap-*/ic_launcher_round.png  圆形启动图标
  app/src/main/res/drawable-nodpi/ic_launcher_foreground.png  自适应前景
  app/src/main/res/drawable-xxhdpi/ic_notification.png        通知栏图标

用法：python tools/make_icons.py
"""

from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
SOURCE = ROOT / "docs" / "app_icons" / "logo" / "记事簿-logo.png"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def load_source() -> Image.Image:
    if not SOURCE.exists():
        raise FileNotFoundError(f"找不到 logo 素材：{SOURCE}")
    return Image.open(SOURCE).convert("RGBA")


def legacy_icon(source: Image.Image, size: int, round_icon: bool = False) -> Image.Image:
    img = source.resize((size * 4, size * 4), Image.LANCZOS)

    mask = Image.new("L", (size * 4, size * 4), 0)
    draw = ImageDraw.Draw(mask)
    if round_icon:
        draw.ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
    else:
        # 素材是整图铺满的，这里补一个圆角遮罩，旧系统上也是圆角图标
        draw.rounded_rectangle(
            [0, 0, size * 4 - 1, size * 4 - 1],
            radius=int(size * 4 * 0.22),
            fill=255,
        )

    out = Image.new("RGBA", (size * 4, size * 4), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out.resize((size, size), Image.LANCZOS)


def adaptive_foreground(source: Image.Image, size: int = 432) -> Image.Image:
    """整图铺满自适应图标（108dp），系统按圆形/方形遮罩裁切即可。"""
    return source.resize((size, size), Image.LANCZOS)


def notification_icon(size: int = 72) -> Image.Image:
    scale = 8
    big = size * scale
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img, "RGBA")

    width, height = big * 0.54, big * 0.68
    left, top = (big - width) / 2, (big - height) / 2
    white = (255, 255, 255, 255)

    draw.rounded_rectangle(
        [left, top, left + width, top + height],
        radius=width * 0.14,
        fill=white,
    )
    # 装订线与文字线挖空，小尺寸也能辨认
    spine_x = left + width * 0.28
    draw.line(
        [(spine_x, top), (spine_x, top + height)],
        fill=(0, 0, 0, 0),
        width=int(width * 0.045),
    )
    for ratio in (0.3, 0.5, 0.7):
        y = top + height * ratio
        draw.rounded_rectangle(
            [spine_x + width * 0.14, y, left + width * 0.86, y + height * 0.055],
            radius=height * 0.025,
            fill=(0, 0, 0, 0),
        )
    return img.resize((size, size), Image.LANCZOS)


def main() -> None:
    source = load_source()

    for density, size in DENSITIES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        legacy_icon(source, size).save(folder / "ic_launcher.png")
        legacy_icon(source, size, round_icon=True).save(
            folder / "ic_launcher_round.png"
        )
        print(f"mipmap-{density}: {size}x{size}")

    fg_dir = RES / "drawable-nodpi"
    fg_dir.mkdir(parents=True, exist_ok=True)
    adaptive_foreground(source).save(fg_dir / "ic_launcher_foreground.png")
    print("drawable-nodpi/ic_launcher_foreground.png: 432x432")

    notify_dir = RES / "drawable-xxhdpi"
    notify_dir.mkdir(parents=True, exist_ok=True)
    notification_icon().save(notify_dir / "ic_notification.png")
    print("drawable-xxhdpi/ic_notification.png: 72x72")


if __name__ == "__main__":
    main()
