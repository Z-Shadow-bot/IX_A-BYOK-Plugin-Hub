#!/usr/bin/env python3
"""插件包结构校验（不需要私钥）。

用途：提 PR 之前自检，也用于 CI。它不替代宿主侧的完整校验（宿主还会验签名、
核对 apk 摘要、检查 Android 版本），但能把"明显会导入失败"的问题提前挡掉。

两种用法：

  # 1) 只有源码，检查 plugin.json + 刚编译出来的 apk
  python tools/validate_plugin.py \
      --manifest samples/hello-plugin/plugin.json \
      --apk samples/hello-plugin/build/outputs/apk/debug/hello-plugin-debug.apk

  # 2) 已经打好包，连结构和签名一起检查（需要 openssl 在 PATH 里）
  python tools/validate_plugin.py --zip dist/hello-plugin-1.0.0.zip \
      --public-key tools/plugin_public.pem

退出码：0 = 通过（可能有 warning），1 = 有 FAIL。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import zipfile

# 与 sdk/IxSdk.kt 的 KNOWN_PERMISSIONS 保持一致
KNOWN_PERMISSIONS = {
    "llm", "network", "storage", "notifications", "background",
    "camera", "microphone", "clipboard", "location",
}

ID_PATTERN = re.compile(r"^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$")
SHA256_PATTERN = re.compile(r"^[0-9a-f]{64}$")
PUBLISHER_ID_PATTERN = re.compile(r"^[A-Za-z0-9._-]{2,64}$")
ZERO_DIGEST = "0" * 64

MAX_ZIP_BYTES = 512 * 1024 * 1024
MAX_APK_BYTES = 400 * 1024 * 1024
SDK_VERSION = 2
MIN_ANDROID_SDK = 26

results: list[tuple[str, str]] = []  # (level, message)


def ok(msg: str) -> None:
    results.append(("OK", msg))


def warn(msg: str) -> None:
    results.append(("WARN", msg))


def fail(msg: str) -> None:
    results.append(("FAIL", msg))


def sha256_of_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_of_file(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


# ---------------------------------------------------------------- manifest

def check_manifest(manifest: dict) -> None:
    plugin_id = str(manifest.get("id", "")).strip()
    if not plugin_id:
        fail("缺少 id")
    elif not ID_PATTERN.match(plugin_id):
        fail(f"id 非法：{plugin_id!r}，必须是反向域名风格，如 dev.ix.plugin.foo 或 user.foo")
    else:
        ok(f"id 合法：{plugin_id}")

    if not str(manifest.get("name", "")).strip():
        warn("没有 name，插件列表里会显示成 id")
    if not str(manifest.get("description", "")).strip():
        warn("没有 description，列表里只有名字")

    if not str(manifest.get("version", "")).strip():
        fail("缺少 version")
    version_code = manifest.get("versionCode", 0)
    if not isinstance(version_code, int) or version_code <= 0:
        fail("versionCode 必须是正整数")
    else:
        ok(f"版本：{manifest.get('version')} ({version_code})")

    entry = str(manifest.get("entryClass", "")).strip()
    if not entry:
        fail("缺少 entryClass")
    elif " " in entry or entry.startswith(".") or "$" in entry:
        fail(f"entryClass 不像类全名：{entry!r}")
    else:
        ok(f"入口类：{entry}")

    required_sdk = manifest.get("requiredSdk", 1)
    if required_sdk > SDK_VERSION:
        fail(f"requiredSdk={required_sdk} 高于宿主支持的 v{SDK_VERSION}")
    else:
        ok(f"requiredSdk={required_sdk}（宿主 v{SDK_VERSION}）")

    min_android = manifest.get("minAndroidSdk", MIN_ANDROID_SDK)
    if min_android < MIN_ANDROID_SDK:
        warn(f"minAndroidSdk={min_android} 低于平台下限 {MIN_ANDROID_SDK}，宿主会按 26 处理")
    if min_android > 36:
        warn(f"minAndroidSdk={min_android} 高于当前 compileSdk，模拟器上会装不上")

    permissions = manifest.get("permissions", [])
    if not isinstance(permissions, list):
        fail("permissions 必须是数组")
    else:
        unknown = [p for p in permissions if p not in KNOWN_PERMISSIONS]
        if unknown:
            warn(f"这些权限不在白名单里，导入时会被静默丢弃：{unknown}")
        if "llm" in permissions:
            ok("声明了 llm 权限")
        elif "llm" in KNOWN_PERMISSIONS and manifest.get("permissions"):
            warn("没声明 llm，但插件里如果调了 host.llm，记得补上")

    theme = str(manifest.get("theme", "")).strip()
    if theme and not theme.startswith("Theme."):
        warn(f"theme={theme!r} 通常以 Theme. 开头，确认插件资源表里有这个名字")

    apk_file = str(manifest.get("apkFile", "plugin.apk")).strip() or "plugin.apk"
    if "/" in apk_file or "\\" in apk_file or ".." in apk_file:
        fail("apkFile 必须是 zip 内的单个条目名，不能带路径")

    publisher = manifest.get("publisher")
    if not isinstance(publisher, dict):
        fail("缺少 publisher 块。IX 1.1 起每个包必须自带发布者公钥，请用 "
             "tools/pack_plugin.py --publisher-id 打包")
    else:
        publisher_id = str(publisher.get("id", "")).strip()
        if not PUBLISHER_ID_PATTERN.match(publisher_id):
            fail(f"publisher.id 非法：{publisher_id!r}，只允许字母数字点下划线短横线")
        else:
            ok(f"发布者：{publisher_id}")
        key_pem = str(publisher.get("key", ""))
        if "BEGIN PUBLIC KEY" not in key_pem:
            fail("publisher.key 不是 PEM 公钥")
        else:
            fingerprint = fingerprint_of_pem(key_pem)
            if fingerprint is None:
                fail("publisher.key 无法解析（确认是 RSA 公钥、SPKI 格式）")
            else:
                ok(f"发布者公钥指纹：{fingerprint}")

    digest = str(manifest.get("apkSha256", "")).strip().lower()
    if not SHA256_PATTERN.match(digest):
        fail("apkSha256 不是 64 位十六进制摘要")
    elif digest == ZERO_DIGEST:
        warn("apkSha256 还是占位符（64 个 0），必须用 tools/pack_plugin.py 打包才会写入真实值")
    else:
        ok(f"apkSha256 已填：{digest[:16]}…")


# ---------------------------------------------------------------- apk

def check_apk(name: str, data: bytes, declared_digest: str | None) -> None:
    if len(data) > MAX_APK_BYTES:
        fail(f"{name} 超过宿主上限 400 MB（{len(data)} 字节）")
        return

    try:
        zip_file = zipfile.ZipFile(__import__("io").BytesIO(data))
        names = [i.filename for i in zip_file.infolist() if not i.is_dir()]
    except Exception as exc:  # noqa: BLE001
        fail(f"{name} 不是有效的 zip/apk：{exc}")
        return

    if not any(re.match(r"^classes\d*\.dex$", n) for n in names):
        fail(f"{name} 里没有 classes.dex，确认是 application 模块（不是 library）")
    else:
        ok(f"{name} 含 dex")

    natives = [n for n in names if n.startswith("lib/") and n.endswith(".so")]
    if natives:
        fail(f"{name} 自带 {len(natives)} 个 .so：宿主不支持从插件加载原生库（可写目录不能 dlopen）。"
             f"把库打进宿主，或用宿主已有的（例如 SQLCipher）。首个：{natives[0]}")
    else:
        ok(f"{name} 没有自带 .so")

    assets = sum(len(zip_file.read(n)) for n in names if n.startswith("assets/"))
    if assets:
        ok(f"{name} assets 共 {assets / 1024 / 1024:.2f} MB（{sum(1 for n in names if n.startswith('assets/'))} 个文件）")

    actual = sha256_of_bytes(data)
    if declared_digest is None:
        ok(f"{name} sha256 = {actual}（把它写进 plugin.json 的 apkSha256）")
    elif declared_digest == ZERO_DIGEST:
        warn(f"{name} sha256 = {actual}，但 plugin.json 里还是占位符")
    elif actual != declared_digest:
        fail(f"{name} 摘要不匹配：声明 {declared_digest[:16]}… 实际 {actual[:16]}…（apk 换过了就重新打包）")
    else:
        ok(f"{name} 摘要与 plugin.json 一致")


# ---------------------------------------------------------------- zip

def fingerprint_of_pem(pem_text: str) -> str | None:
    """与宿主同一口径：sha256(SubjectPublicKeyInfo DER)。"""
    try:
        proc = subprocess.run(
            ["openssl", "pkey", "-pubin", "-outform", "DER"],
            input=pem_text.encode("ascii"),
            capture_output=True,
            timeout=30,
        )
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return None
    if proc.returncode != 0 or not proc.stdout:
        return None
    return "sha256:" + hashlib.sha256(proc.stdout).hexdigest()


def root_fingerprints(directory: str) -> set[str]:
    import glob

    result: set[str] = set()
    for path in sorted(glob.glob(os.path.join(directory, "*.pem"))):
        try:
            with open(path, "r", encoding="ascii") as handle:
                fingerprint = fingerprint_of_pem(handle.read())
        except Exception:  # noqa: BLE001
            continue
        if fingerprint:
            result.add(fingerprint)
    return result


def check_trust_store(publishers: str, roots: str) -> None:
    """校验 publishers.json + .sig 是否是根私钥签的，顺便把内容念一遍。"""
    payload = open(publishers, "rb").read()
    sig_path = publishers + ".sig"
    if not os.path.isfile(sig_path):
        fail(f"缺少 {os.path.basename(sig_path)}")
        return
    matched = None
    for path in sorted(__import__("glob").glob(os.path.join(roots, "*.pem"))):
        proc = subprocess.run(
            ["openssl", "dgst", "-sha256", "-verify", path, "-signature", sig_path, publishers],
            capture_output=True,
            timeout=60,
        )
        if proc.returncode == 0:
            matched = path
            break
    if not matched:
        fail("发布者名单签名无效：被改过，或签名用的不是根私钥")
        return
    ok(f"发布者名单签名有效（由 {os.path.basename(matched)} 验证）")

    data = json.loads(payload.decode("utf-8"))
    ok(f"名单 revision={data.get('revision')} issuedAt={data.get('issuedAt') or '-'} "
       f"publishers={len(data.get('publishers', []))} "
       f"revokedKeys={len((data.get('revoked') or {}).get('keys', []))} "
       f"revokedPlugins={len((data.get('revoked') or {}).get('plugins', []))}")
    for item in data.get("publishers", []):
        warn(f"已登记发布者：{item.get('id')} ({item.get('name')}) "
             f"status={item.get('status')} plugins={item.get('plugins') or '不限'}")


def verify_signature(manifest_bytes: bytes, signature: bytes, public_key: str) -> None:
    if not os.path.isfile(public_key):
        warn(f"找不到公钥 {public_key}，跳过验签")
        return
    with tempfile.TemporaryDirectory() as tmp:
        json_path = os.path.join(tmp, "plugin.json")
        sig_path = os.path.join(tmp, "signature.bin")
        with open(json_path, "wb") as handle:
            handle.write(manifest_bytes)
        with open(sig_path, "wb") as handle:
            handle.write(signature)
        try:
            proc = subprocess.run(
                ["openssl", "dgst", "-sha256", "-verify", public_key,
                 "-signature", sig_path, json_path],
                capture_output=True, text=True, timeout=60,
            )
        except FileNotFoundError:
            warn("PATH 里没有 openssl，跳过验签")
            return
        except subprocess.TimeoutExpired:
            warn("openssl 验签超时，跳过")
            return
    if proc.returncode == 0:
        ok("签名校验通过（与给定公钥配套）")
    else:
        fail(f"签名校验失败：这把公钥解不开这个包。要么私钥不对，要么 plugin.json 被打包后改过。"
             f"（openssl: {proc.stderr.strip()[:120]}）")


def check_zip(
    path: str,
    public_key: str | None,
    skip_signature: bool = False,
    roots: str | None = None,
) -> dict:
    size = os.path.getsize(path)
    if size > MAX_ZIP_BYTES:
        fail(f"zip 超过宿主上限 512 MB（{size} 字节）")
    else:
        ok(f"zip 大小 {size / 1024:.1f} KB")

    try:
        zip_file = zipfile.ZipFile(path)
    except Exception as exc:  # noqa: BLE001
        fail(f"不是有效的 zip：{exc}")
        return {}

    names = [i.filename for i in zip_file.infolist() if not i.is_dir()]

    if "plugin.json" not in names:
        fail("zip 根目录没有 plugin.json（不要套一层文件夹）")
        return {}
    if "signature.bin" not in names:
        fail("zip 根目录没有 signature.bin，宿主会拒绝导入")
    else:
        ok("signature.bin 存在")

    nested = [n for n in names if "/" in n and not n.startswith(("preview/", "assets/"))]
    stray_dirs = {n.split("/")[0] for n in names if "/" in n} - {"preview", "assets"}
    if stray_dirs and "plugin.apk" not in names:
        fail(f"zip 里套了子目录 {sorted(stray_dirs)}，三个必需文件必须在根目录")
        return {}

    manifest_bytes = zip_file.read("plugin.json")
    if len(manifest_bytes) > 64 * 1024:
        fail("plugin.json 超过 64 KB")
    try:
        manifest = json.loads(manifest_bytes.decode("utf-8"))
    except Exception as exc:  # noqa: BLE001
        fail(f"plugin.json 不是合法 JSON：{exc}")
        return {}

    check_manifest(manifest)

    apk_name = str(manifest.get("apkFile", "plugin.apk")).strip() or "plugin.apk"
    if apk_name not in names:
        fail(f"zip 里找不到 {apk_name}")
        return manifest

    digest = str(manifest.get("apkSha256", "")).strip().lower()
    check_apk(f"zip!{apk_name}", zip_file.read(apk_name), digest)

    # 验签：用包内自带的 publisher.key，而不是外部给的公钥。
    # 这才是宿主做的事——"包是不是声称的那把钥匙签的"。
    publisher = manifest.get("publisher") or {}
    key_pem = str(publisher.get("key", ""))
    fingerprint = fingerprint_of_pem(key_pem) if key_pem else None

    if "signature.bin" in names and not skip_signature and key_pem:
        with tempfile.TemporaryDirectory() as tmp:
            key_path = os.path.join(tmp, "publisher.pem")
            with open(key_path, "w", encoding="ascii") as handle:
                handle.write(key_pem)
            verify_signature(manifest_bytes, zip_file.read("signature.bin"), key_path)
    elif skip_signature:
        warn("按要求跳过验签（CI 用；发版前请本地或由维护者再验一次）")

    # 信任判定：指纹是不是宿主内置的根公钥
    if fingerprint and roots:
        roots_set = root_fingerprints(roots)
        if not roots_set:
            warn(f"{roots} 里没读到可用的根公钥，跳过信任判定")
        elif fingerprint in roots_set:
            ok("发布者是宿主内置根密钥，装上即可用")
        else:
            warn("发布者不是内置根密钥 —— 宿主只有在 publishers.json 里登记过这个指纹才会接受")

    if nested:
        warn(f"zip 里有额外条目（一般只有 preview/ 和 assets/ 是预期的）：{nested[:5]}")
    return manifest


# ---------------------------------------------------------------- main

def main() -> int:
    parser = argparse.ArgumentParser(description="校验 IX 插件包结构（不需要私钥）")
    parser.add_argument("--manifest", help="plugin.json 路径")
    parser.add_argument("--apk", help="刚编译出来的 apk 路径")
    parser.add_argument("--zip", help="已经打好的插件 zip")
    parser.add_argument("--public-key", help="验签公钥，默认 tools/plugin_public.pem")
    parser.add_argument("--skip-signature", action="store_true",
                        help="跳过验签（CI / fork 自检用，签名由维护者在发版前验）")
    parser.add_argument("--roots", help="根公钥目录，给了就顺便判断发布者是不是内置根")
    parser.add_argument("--trust", help="校验发布者名单：publishers.json 路径")
    args = parser.parse_args()

    if not any([args.manifest, args.apk, args.zip, args.trust]):
        parser.error("至少给一个：--manifest / --apk / --zip / --trust")

    if args.trust:
        if not args.roots:
            parser.error("--trust 需要同时给 --roots")
        check_trust_store(args.trust, args.roots)

    if args.zip:
        check_zip(args.zip, args.public_key, args.skip_signature, args.roots)
    elif args.manifest or args.apk:
        if not args.manifest:
            parser.error("给 --apk 时必须同时给 --manifest")
        try:
            manifest = json.loads(open(args.manifest, "r", encoding="utf-8").read())
        except Exception as exc:  # noqa: BLE001
            print(f"[FAIL] 读不了 {args.manifest}：{exc}")
            return 1
        check_manifest(manifest)
        if args.apk:
            declared = str(manifest.get("apkSha256", "")).strip().lower()
            check_apk(os.path.basename(args.apk), open(args.apk, "rb").read(), declared)
        else:
            warn("没给 --apk，跳过 apk 检查")

    fails = [m for level, m in results if level == "FAIL"]
    warns = [m for level, m in results if level == "WARN"]

    for level, message in results:
        print(f"[{level}] {message}")

    print()
    if fails:
        print(f"结果：{len(fails)} 项 FAIL、{len(warns)} 项 WARN。修完再提 PR。")
        return 1
    print(f"结果：通过（{len(warns)} 项 WARN 可以不管，但最好看一眼）。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
