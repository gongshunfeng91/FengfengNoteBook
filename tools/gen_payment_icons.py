#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把微信 / 支付宝的官方标志（simple-icons 的单色路径）转成 Android VectorDrawable。

产物：
  app/src/main/res/drawable/ic_payment_wechat.xml
  app/src/main/res/drawable/ic_payment_alipay.xml

用法：python tools/gen_payment_icons.py
说明：这两个标志版权归各自公司所有，仅用于本应用内的支付方式标识。
"""

import pathlib
import re
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable"

ICONS = {
    "wechat": "ic_payment_wechat",
    "alipay": "ic_payment_alipay",
    "tiktok": "ic_payment_douyin",
}

TEMPLATE = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{path}" />
</vector>
"""


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for slug, name in ICONS.items():
        url = f"https://cdn.jsdelivr.net/npm/simple-icons@latest/icons/{slug}.svg"
        svg = urllib.request.urlopen(url, timeout=30).read().decode("utf-8")
        match = re.search(r'\sd="([^"]+)"', svg)
        if not match:
            print(f"❌ {slug}: 没找到 path")
            continue

        path = match.group(1)
        (OUT / f"{name}.xml").write_text(
            TEMPLATE.format(path=path), encoding="utf-8"
        )
        print(f"✅ {name}.xml  path 长度 {len(path)}")


if __name__ == "__main__":
    main()
