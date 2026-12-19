#!/usr/bin/env python3
"""把 APK 打成 IX 插件包（zip）。

做的事，顺序固定：
1. 从签名私钥推导出公钥，写进 plugin.json 的 publisher 块（自签自证）
2. 计算 apk 的 sha256 并写入 apkSha256
3. 把这份 plugin.json 的字节原样作为签名载荷，用私钥做分离式签名 -> signature.bin
4. 把 plugin.json / signature.bin / plugin.apk / preview/* 打成 zip

为什么 public key 要写进 manifest：宿主不允许"只带一个签名"，它要能自己判断
"这个签名是不是由包里声称的那把钥匙签的"（自洽），再判断"那把钥匙是否被信任"
（信任列表）。两件事分开，第三方才能在不动宿主的前提下自己发插件。

签名覆盖的是 plugin.json 的原始字节，所以第 3 步写出的那份文件必须就是第 2 步签的那份，
中间不允许再序列化一次。宿主侧也是拿 zip 里的原始字节去验签的。

用法：
  python tools/pack_plugin.py \
      --apk samples/hello-plugin/build/outputs/apk/debug/hello-plugin-debug.apk \
      --manifest samples/hello-plugin/plugin.json \
      --key tools/keys/plugin_private.pem \
      --publisher-id dev.ix.official \
      --out dist/hello-plugin-1.0.0.zip
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

FIXED_TIME = (2020, 1, 1, 0, 0, 0)
REQUIRED_FIELDS = ("id", "version", "versionCode", "entryClass")


def sha256_of(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_openssl() -> str:
    for candidate in ("openssl", "openssl.exe"):
        path = shutil.which(candidate)
        if path:
            return path
    sys.exit("找不到 openssl，请先安装或在 Git Bash 环境里运行本脚本")


def public_key_of(private_pem: str, openssl: str) -> tuple[str, str]:
    """用私钥推导 PEM 公钥，并返回 (公钥文本, sha256 指纹)。"""
    result = subprocess.run(
        [openssl, "pkey", "-in", private_pem, "-pubout", "-outform", "PEM"],
        capture_output=True,
        check=True,
    )
    public_pem = result.stdout.decode("ascii").strip()
    der = subprocess.run(
        [openssl, "pkey", "-pubin", "-outform", "DER"],
        input=public_pem.encode("ascii"),
        capture_output=True,
        check=True,
    ).stdout
    return public_pem, "sha256:" + hashlib.sha256(der).hexdigest()


def root_fingerprints(directory: str) -> set[str]:
    """读出目录下所有 .pem 的指纹，用来判断这次签名的钥匙是不是内置根。"""
    import glob

    fingerprints: set[str] = set()
    openssl = find_openssl()
    for path in sorted(glob.glob(os.path.join(directory, "*.pem"))):
        try:
            der = subprocess.run(
                [openssl, "pkey", "-pubin", "-in", path, "-outform", "DER"],
                capture_output=True,
                check=True,
            ).stdout
            fingerprints.add("sha256:" + hashlib.sha256(der).hexdigest())
        except subprocess.CalledProcessError:
            continue
    return fingerprints


def main() -> None:
    parser = argparse.ArgumentParser(description="打包 IX 插件 zip")
    parser.add_argument("--apk", required=True, help="插件 APK 路径")
    parser.add_argument("--manifest", required=True, help="plugin.json 路径")
    parser.add_argument("--key", required=True, help="RSA 私钥 PEM 路径")
    parser.add_argument("--out", required=True, help="输出 zip 路径")
    parser.add_argument(
        "--publisher-id",
        default=None,
        help="发布者标识，写入 plugin.json 的 publisher.id；默认沿用 manifest 里已有的值",
    )
    parser.add_argument("--preview", default=None, help="可选：预览图目录")
    parser.add_argument(
        "--roots",
        default=None,
        help="可选：根公钥目录，用于提示本次签名是否由内置根密钥完成",
    )
    parser.add_argument("--apk-name", default="plugin.apk", help="zip 内 apk 条目名")
    args = parser.parse_args()

    for path in (args.apk, args.manifest, args.key):
        if not os.path.isfile(path):
            sys.exit(f"文件不存在：{path}")

    with open(args.manifest, "r", encoding="utf-8") as handle:
        manifest = json.load(handle)

    missing = [field for field in REQUIRED_FIELDS if not manifest.get(field)]
    if missing:
        sys.exit(f"plugin.json 缺少必要字段：{', '.join(missing)}")

    openssl = find_openssl()

    existing_publisher = manifest.get("publisher") or {}
    publisher_id = (args.publisher_id or existing_publisher.get("id") or "").strip()
    if not publisher_id:
        sys.exit(
            "缺少发布者标识：请加 --publisher-id（例如 dev.ix.official 或 com.yourteam.app）。\n"
            "这个 id 会写进 plugin.json，用户和日志里都能看到是谁发的包。"
        )

    public_pem, fingerprint = public_key_of(args.key, openssl)
    manifest["publisher"] = {"id": publisher_id, "key": public_pem}
    manifest["apkFile"] = args.apk_name
    manifest["apkSha256"] = sha256_of(args.apk)

    payload = json.dumps(manifest, ensure_ascii=False, indent=2).encode("utf-8")

    workdir = tempfile.mkdtemp(prefix="ix-pack-")
    try:
        manifest_path = os.path.join(workdir, "plugin.json")
        signature_path = os.path.join(workdir, "signature.bin")

        with open(manifest_path, "wb") as handle:
            handle.write(payload)

        subprocess.run(
            [openssl, "dgst", "-sha256", "-sign", args.key,
             "-out", signature_path, manifest_path],
            check=True,
        )

        os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)

        with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as archive:
            info = zipfile.ZipInfo("plugin.json", date_time=FIXED_TIME)
            info.external_attr = 0o644 << 16
            archive.writestr(info, payload, compress_type=zipfile.ZIP_DEFLATED)

            sig_info = zipfile.ZipInfo("signature.bin", date_time=FIXED_TIME)
            sig_info.external_attr = 0o644 << 16
            with open(signature_path, "rb") as handle:
                archive.writestr(sig_info, handle.read(), compress_type=zipfile.ZIP_DEFLATED)

            # APK 本身已经是压缩包，再压一遍只浪费 CPU，收益接近于零
            archive.write(args.apk, args.apk_name, compress_type=zipfile.ZIP_STORED)

            if args.preview and os.path.isdir(args.preview):
                for name in sorted(os.listdir(args.preview)):
                    full = os.path.join(args.preview, name)
                    if os.path.isfile(full):
                        archive.write(full, f"preview/{name}", compress_type=zipfile.ZIP_DEFLATED)
    finally:
        shutil.rmtree(workdir, ignore_errors=True)

    size_kb = os.path.getsize(args.out) / 1024
    print("打包完成")
    print(f"  插件      : {manifest['id']} v{manifest['version']} ({manifest['versionCode']})")
    print(f"  输出      : {os.path.abspath(args.out)}  ({size_kb:.1f} KB)")
    print(f"  发布者    : {publisher_id}")
    print(f"  公钥指纹  : {fingerprint}")
    print(f"  apk 摘要  : {manifest['apkSha256']}")
    print(f"  zip 摘要  : {sha256_of(args.out)}")

    if args.roots:
        roots = root_fingerprints(args.roots)
        if fingerprint in roots:
            print("  信任状态  : 用的是宿主内置根密钥，属于官方插件，任何 IX 都能装")
        elif roots:
            print("  信任状态  : 不是根密钥 —— 需要把上面的指纹登记进宿主 publishers.json 才能导入")
    else:
        print("  信任状态  : 未核对。若这不是官方根密钥，请把公钥指纹提交给 IX 维护者登记。")

    print("把 zip 摘要贴到 GitHub Release 里，用户下载后比对即可确认文件没被替换。")


if __name__ == "__main__":
    main()
