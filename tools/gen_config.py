#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
飞书配置加密工具（锋锋记事簿）

用法：
    python gen_config.py -f config.json
    python gen_config.py -f config.json --output token.txt
    python gen_config.py --decrypt "FFNB:xxxxx"

config.json 共 11 个字段（8 张表 = 5 张业务表 + 3 张选项表）：
    {
      "app_id":     "cli_xxxxxxxxxxxxxxxx",
      "app_secret": "xxxxxxxxxxxxxxxx",
      "app_token":  "TdD7b9jeQafZI9s37D6cCga6nfe",

      "ledger_table_id":          "tbl...",   # 记账簿
      "exercise_table_id":        "tbl...",   # 运动记录表
      "social_gift_table_id":     "tbl...",   # 人情往来表
      "birthday_table_id":        "tbl...",   # 生日表
      "fish_table_id":            "tbl...",   # 钓鱼日记

      "ledger_category_table_id": "tbl...",   # 记账分类（选项表）
      "exercise_type_table_id":   "tbl...",   # 运动类型（选项表）
      "fish_species_table_id":    "tbl..."    # 鱼的种类（选项表）
    }

说明：表 ID 全部必填。三张选项表如果不想上云，可以在 App 向导里留空，
但配置串工具要求齐全（配置串由维护者生成，不面向普通用户）。

密钥直接写在本文件里（见 CONFIG_SALT），App 端用同一个值解密。
"""

import argparse
import base64
import json
import os
import re
import sys

from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF
from cryptography.hazmat.primitives import hashes

PREFIX = "FFNB"
AAD = b"FFNB"

# ──────────────────────────────────────────────────────────────
# 配置串加密密钥
#
# ⚠️ 必须与 App 端 `data/config/ConfigPayloadCrypto.kt` 保持一致
#    （CONFIG_SALT / HKDF_HASH_SALT / HKDF_INFO / 前缀 FFNB 三处派生参数），
#    两边不一致会导致解密失败。App 端有单元测试校验互通性。
#
# 改这个值会导致【所有已分发的配置串立刻作废】，所有人都要重新拿配置。
# 除非确认要全员重发，否则不要改。
#
# 说明：这属于「混淆」而非强加密——密钥同时存在于脚本和 APK 里，
# 反编译 APK 能拿到。它防的是明文出现在聊天记录/截图里，不防恶意逆向。
# ──────────────────────────────────────────────────────────────
CONFIG_SALT = "842bb59dcdfd84fa3c36682dd23b989d695e6056392913178dc2d19e3c28ad13"

HKDF_HASH_SALT = b"fengfeng-notebook-config"
HKDF_INFO = b"aes-256-gcm-key"

# 核心凭证
CORE_KEYS = ("app_id", "app_secret", "app_token")

# 8 张表的 table_id（顺序即向导里的展示顺序）
TABLE_KEYS = (
    "ledger_table_id",
    "exercise_table_id",
    "social_gift_table_id",
    "birthday_table_id",
    "fish_table_id",
    "ledger_category_table_id",
    "exercise_type_table_id",
    "fish_species_table_id",
)

ALL_KEYS = CORE_KEYS + TABLE_KEYS

_TOKEN_RE = re.compile(r"^[A-Za-z0-9_-]{8,64}$")


def _derive_key(salt: bytes) -> bytes:
    return HKDF(
        algorithm=hashes.SHA256(),
        length=32,
        salt=HKDF_HASH_SALT,
        info=HKDF_INFO,
    ).derive(salt)


def load_salt() -> bytes:
    """返回配置串加密用的 salt（硬编码在 CONFIG_SALT）。"""
    return CONFIG_SALT.encode()


def encrypt(payload: dict, salt: bytes) -> str:
    raw = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode()
    nonce = os.urandom(12)
    sealed = AESGCM(_derive_key(salt)).encrypt(nonce, raw, AAD)
    return PREFIX + ":" + base64.urlsafe_b64encode(nonce + sealed).decode().rstrip("=")


def decrypt(text: str, salt: bytes) -> dict:
    text = text.strip()
    if not text.startswith(PREFIX + ":"):
        raise ValueError(f"格式不正确，应以 {PREFIX}: 开头")
    b64 = text[len(PREFIX) + 1:]
    try:
        blob = base64.urlsafe_b64decode(b64 + "=" * ((-len(b64)) % 4))
    except Exception:
        raise ValueError("不是合法的 Base64")
    if len(blob) <= 28:
        raise ValueError("内容长度异常，可能复制不完整")
    try:
        raw = AESGCM(_derive_key(salt)).decrypt(blob[:12], blob[12:], AAD)
    except Exception:
        raise ValueError("解密失败：内容被改动，或 salt 不匹配")
    return json.loads(raw.decode())


def read_config(path: str) -> dict:
    if not os.path.exists(path):
        raise SystemExit(f"配置文件不存在：{path}")
    try:
        data = json.load(open(path, encoding="utf-8-sig"))
    except json.JSONDecodeError as e:
        raise SystemExit(f"配置文件不是合法 JSON：{e}")
    if not isinstance(data, dict):
        raise SystemExit("配置文件根节点必须是 JSON 对象")

    def get(k):
        v = data.get(k, "")
        return v.strip() if isinstance(v, str) else ""

    cfg = {k: get(k) for k in ALL_KEYS}
    missing = [k for k, v in cfg.items() if not v]
    if missing:
        raise SystemExit("缺少字段：" + ", ".join(missing))

    extra = [k for k in data if k not in ALL_KEYS]
    if extra:
        print("提示：以下字段不认识，已忽略：" + ", ".join(extra), file=sys.stderr)
    return cfg


def validate(cfg: dict) -> None:
    if not cfg["app_id"].startswith("cli_"):
        raise SystemExit("app_id 应以 cli_ 开头")
    if not _TOKEN_RE.match(cfg["app_token"]):
        raise SystemExit(f"app_token 格式不正确：{cfg['app_token']}")
    for k in TABLE_KEYS:
        if not cfg[k].startswith("tbl"):
            raise SystemExit(f"{k} 应以 tbl 开头：{cfg[k]}")
    dup = {}
    for k in TABLE_KEYS:
        dup.setdefault(cfg[k], []).append(k)
    same = {v: ks for v, ks in dup.items() if len(ks) > 1}
    if same:
        detail = "；".join(f"{v} ← {', '.join(ks)}" for v, ks in same.items())
        raise SystemExit("以下表 ID 重复，请检查：" + detail)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("-f", "--file", help="配置文件（推荐）")
    ap.add_argument("--app-id")
    ap.add_argument("--app-secret")
    ap.add_argument("--app-token")
    ap.add_argument(
        "--tables",
        help="只含 8 个 table_id 的 JSON 文件（配合 --app-id/--app-secret/--app-token 使用）",
    )
    ap.add_argument("--decrypt", help="解密一段配置串")
    ap.add_argument("--output", help="把加密串写入文件")
    args = ap.parse_args()

    salt = load_salt()

    if args.decrypt:
        try:
            p = decrypt(args.decrypt, salt)
        except ValueError as e:
            raise SystemExit(str(e))
        print(f"{'v':<26}{p.get('v', 1)}")
        for k in ALL_KEYS:
            print(f"{k:<26}{p.get(k, '')}")
        return 0

    if args.file:
        cfg = read_config(args.file)
    else:
        if not (args.app_id and args.app_secret and args.app_token and args.tables):
            raise SystemExit(
                "请用 -f config.json，或同时提供 --app-id/--app-secret/--app-token/--tables"
            )
        try:
            tables = json.load(open(args.tables, encoding="utf-8-sig"))
        except Exception as e:
            raise SystemExit(f"读取表 ID 文件失败：{e}")
        cfg = {
            "app_id": args.app_id.strip(),
            "app_secret": args.app_secret.strip(),
            "app_token": args.app_token.strip(),
        }
        for k in TABLE_KEYS:
            v = tables.get(k, "")
            cfg[k] = v.strip() if isinstance(v, str) else ""
        missing = [k for k in TABLE_KEYS if not cfg[k]]
        if missing:
            raise SystemExit("表 ID 文件缺少字段：" + ", ".join(missing))

    validate(cfg)
    token = encrypt({"v": 3, **cfg}, salt)

    # 只输出加密串，不打印任何明文（避免 secret 出现在终端回滚/截图/日志里）
    print(token)

    if args.output:
        open(args.output, "w", encoding="utf-8").write(token)
    return 0


if __name__ == "__main__":
    sys.exit(main())
