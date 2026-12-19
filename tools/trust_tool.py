#!/usr/bin/env python3
"""IX 信任名单工具：生成发布者密钥、登记发布者、吊销、签名、校验。

信任模型有三层，本工具负责维护后两层：

    根公钥（打包进 APK，受 APK 签名保护）
      └─ publishers.json（由任一根私钥签名）→ 批准某个第三方公钥
           └─ revoked（同一份文件里）→ 吊销公钥 / 吊销某个插件的旧版本

改完名单一定要重新 `sign`，否则宿主会认为名单被篡改（签名对不上）并整体关掉导入功能。

常用命令：

  # 1. 生成一把发布者密钥（第三方自己跑这一步，私钥自己留着）
  python tools/trust_tool.py keygen --id com.example.team --out keys/example

  # 2. 维护者把对方的公钥登记进名单
  python tools/trust_tool.py register --publishers app/src/main/assets/trust/publishers.json \\
      --pub keys/example.pub.pem --id com.example.team --name "示例小组"

  # 3. 用根私钥给名单签名（每次改动后都要跑）
  python tools/trust_tool.py sign --publishers app/src/main/assets/trust/publishers.json \\
      --key tools/keys/plugin_private.pem

  # 4. 吊销一个泄露的公钥 / 一个有洞的插件版本
  python tools/trust_tool.py revoke-key --publishers ... --fingerprint sha256:abcd...
  python tools/trust_tool.py revoke-plugin --publishers ... --id dev.ix.plugin.xianyu \\
      --max-version-code 113 --reason "113 及以下会把 Key 明文写到日志"

  # 5. 校验名单，确认签名和根公钥配套
  python tools/trust_tool.py verify --publishers ... --roots app/src/main/assets/trust/roots
"""

from __future__ import annotations

import argparse
import glob
import hashlib
import json
import os
import shutil
import subprocess
import sys


# ---------------------------------------------------------------- 基础工具


def find_openssl() -> str:
    for candidate in ("openssl", "openssl.exe"):
        path = shutil.which(candidate)
        if path:
            return path
    sys.exit("找不到 openssl，请先安装或在 Git Bash 环境里运行本脚本")


def spki_der(pub_pem_path: str) -> bytes:
    return subprocess.run(
        [find_openssl(), "pkey", "-pubin", "-in", pub_pem_path, "-outform", "DER"],
        capture_output=True,
        check=True,
    ).stdout


def fingerprint_of_file(pub_pem_path: str) -> str:
    return "sha256:" + hashlib.sha256(spki_der(pub_pem_path)).hexdigest()


def load_json(path: str) -> dict:
    with open(path, "r", encoding="utf-8") as handle:
        return json.load(handle)


def save_json(path: str, data: dict) -> None:
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        json.dump(data, handle, ensure_ascii=False, indent=2)
        handle.write("\n")


def bump_revision(data: dict) -> None:
    data["revision"] = int(data.get("revision", 0)) + 1


def empty_store() -> dict:
    return {
        "schema": 1,
        "revision": 1,
        "issuedAt": "",
        "publishers": [],
        "revoked": {"keys": [], "plugins": []},
    }


# ---------------------------------------------------------------- 子命令


def cmd_keygen(args: argparse.Namespace) -> None:
    openssl = find_openssl()
    out = args.out
    os.makedirs(os.path.dirname(os.path.abspath(out)) or ".", exist_ok=True)
    private_path = out if out.endswith(".pem") else out + ".pem"
    public_path = private_path[:-4] + ".pub.pem"
    if os.path.exists(private_path) and not args.force:
        sys.exit(f"私钥已存在：{private_path}（要覆盖请加 --force，覆盖后旧包全部失效）")

    subprocess.run(
        [openssl, "genpkey", "-algorithm", "RSA",
         "-pkeyopt", f"rsa_keygen_bits:{args.bits}", "-out", private_path],
        check=True,
    )
    subprocess.run(
        [openssl, "pkey", "-in", private_path, "-pubout", "-out", public_path],
        check=True,
    )

    fingerprint = fingerprint_of_file(public_path)
    print("生成完成，私钥务必自己留好、绝不外传：")
    print(f"  私钥      : {private_path}")
    print(f"  公钥      : {public_path}")
    print(f"  发布者 id : {args.id}")
    print(f"  公钥指纹  : {fingerprint}")
    print()
    print("下一步：把公钥文件（只传 .pub.pem）和发布者 id 交给 IX 维护者登记。")


def cmd_fingerprint(args: argparse.Namespace) -> None:
    print(fingerprint_of_file(args.pub))


def cmd_register(args: argparse.Namespace) -> None:
    data = load_json(args.publishers) if os.path.exists(args.publishers) else empty_store()
    fingerprint = fingerprint_of_file(args.pub)
    with open(args.pub, "r", encoding="utf-8") as handle:
        key_pem = handle.read().strip()

    publishers = data.setdefault("publishers", [])
    entry = next(
        (item for item in publishers
         if "sha256:" + hashlib.sha256(
             subprocess.run(
                 [find_openssl(), "pkey", "-pubin", "-outform", "DER"],
                 input=item.get("key", "").encode("ascii"),
                 capture_output=True,
             ).stdout
         ).hexdigest() == fingerprint),
        None,
    )
    if entry is None:
        publishers.append({
            "id": args.id,
            "name": args.name or args.id,
            "key": key_pem,
            "status": "active",
            "plugins": [p for p in (args.plugins or "").split(",") if p],
        })
        action = "新增"
    else:
        entry.update({
            "id": args.id,
            "name": args.name or entry.get("name") or args.id,
            "status": "active",
            "plugins": [p for p in (args.plugins or "").split(",") if p] or entry.get("plugins", []),
        })
        action = "更新"

    bump_revision(data)
    save_json(args.publishers, data)
    print(f"{action}发布者：{args.id}  {fingerprint}")
    print(f"名单现有 {len(publishers)} 个发布者，revision={data['revision']}")
    print("别忘了重新签名：tools/trust_tool.py sign --publishers <file> --key <根私钥>")


def cmd_revoke_key(args: argparse.Namespace) -> None:
    data = load_json(args.publishers)
    revoked = data.setdefault("revoked", {}).setdefault("keys", [])
    fp = args.fingerprint.strip().lower()
    if not fp.startswith("sha256:"):
        fp = "sha256:" + fp
    revoked[:] = [item for item in revoked if item.get("fingerprint") != fp]
    revoked.append({"fingerprint": fp, "reason": args.reason or "", "at": args.at or ""})
    bump_revision(data)
    save_json(args.publishers, data)
    print(f"已吊销公钥 {fp}（{args.reason or '未注明原因'}）")
    print("被吊销公钥签过的插件：装不进去，已经装上的也打不开。")


def cmd_revoke_plugin(args: argparse.Namespace) -> None:
    data = load_json(args.publishers)
    revoked = data.setdefault("revoked", {}).setdefault("plugins", [])
    revoked[:] = [item for item in revoked if item.get("id") != args.id]
    revoked.append({
        "id": args.id,
        "maxVersionCode": args.max_version_code,
        "reason": args.reason or "",
        "at": args.at or "",
    })
    bump_revision(data)
    save_json(args.publishers, data)
    print(f"已吊销 {args.id} 的 {args.max_version_code} 及以下版本（{args.reason or '未注明原因'}）")
    print("注意：用户设备上的旧版本要等宿主带上新名单后才会被拦住。")


def cmd_unrevoke(args: argparse.Namespace) -> None:
    data = load_json(args.publishers)
    revoked = data.setdefault("revoked", {})
    before = len(revoked.get("keys", [])) + len(revoked.get("plugins", []))
    if args.fingerprint:
        fp = args.fingerprint.strip().lower()
        if not fp.startswith("sha256:"):
            fp = "sha256:" + fp
        revoked["keys"] = [i for i in revoked.get("keys", []) if i.get("fingerprint") != fp]
    if args.plugin:
        revoked["plugins"] = [i for i in revoked.get("plugins", []) if i.get("id") != args.plugin]
    after = len(revoked.get("keys", [])) + len(revoked.get("plugins", []))
    if before == after:
        sys.exit("没有匹配的吊销条目")
    bump_revision(data)
    save_json(args.publishers, data)
    print(f"已撤销 {before - after} 条吊销记录，revision={data['revision']}")


def cmd_sign(args: argparse.Namespace) -> None:
    openssl = find_openssl()
    payload_path = args.publishers
    sig_path = args.out or payload_path + ".sig"
    subprocess.run(
        [openssl, "dgst", "-sha256", "-sign", args.key, "-out", sig_path, payload_path],
        check=True,
    )
    print(f"已签名：{sig_path}")
    print(f"  载荷：{payload_path}  ({os.path.getsize(payload_path)} B)")
    print(f"  签名：{os.path.getsize(sig_path)} B")
    print("把 publishers.json 和 .sig 一起放进宿主 assets/trust/，然后重新构建宿主。")


def cmd_verify(args: argparse.Namespace) -> None:
    payload = open(args.publishers, "rb").read()
    sig_path = args.signature or args.publishers + ".sig"
    if not os.path.isfile(sig_path):
        sys.exit(f"缺少签名文件：{sig_path}")
    signature = open(sig_path, "rb").read()

    ok_roots = []
    for path in sorted(glob.glob(os.path.join(args.roots, "*.pem"))):
        result = subprocess.run(
            [find_openssl(), "dgst", "-sha256", "-verify", path,
             "-signature", sig_path, args.publishers],
            capture_output=True,
        )
        if result.returncode == 0:
            ok_roots.append((path, fingerprint_of_file(path)))

    if not ok_roots:
        print("签名校验失败：没有任何根公钥能验证通过")
        print("可能原因：签名的不是根私钥；或名单被改过但没重新签名")
        sys.exit(1)

    for path, fingerprint in ok_roots:
        print(f"签名有效，由根公钥验证通过：{os.path.basename(path)}  {fingerprint}")

    data = json.loads(payload.decode("utf-8"))
    publishers = data.get("publishers", [])
    revoked = data.get("revoked", {})
    print(f"名单内容：revision={data.get('revision')} issuedAt={data.get('issuedAt') or '-'} "
          f"publishers={len(publishers)} revokedKeys={len(revoked.get('keys', []))} "
          f"revokedPlugins={len(revoked.get('plugins', []))}")
    for item in publishers:
        print(f"  - {item.get('id')} ({item.get('name')}) status={item.get('status')} "
              f"plugins={item.get('plugins') or '不限'}")


# ---------------------------------------------------------------- 入口


def main() -> None:
    parser = argparse.ArgumentParser(description="IX 信任名单工具")
    sub = parser.add_subparsers(dest="command", required=True)

    p = sub.add_parser("keygen", help="生成发布者 RSA 密钥对")
    p.add_argument("--id", required=True, help="发布者标识，例如 com.example.team")
    p.add_argument("--out", required=True, help="输出路径前缀，例如 keys/example")
    p.add_argument("--bits", type=int, default=3072, help="密钥位数，默认 3072（最低 2048）")
    p.add_argument("--force", action="store_true", help="允许覆盖已存在的私钥")
    p.set_defaults(func=cmd_keygen)

    p = sub.add_parser("fingerprint", help="打印公钥的 sha256 指纹")
    p.add_argument("--pub", required=True)
    p.set_defaults(func=cmd_fingerprint)

    p = sub.add_parser("register", help="把发布者公钥登记进名单")
    p.add_argument("--publishers", required=True)
    p.add_argument("--pub", required=True)
    p.add_argument("--id", required=True)
    p.add_argument("--name", default=None)
    p.add_argument("--plugins", default=None, help="可选：限定该发布者只能发这些插件 id，逗号分隔")
    p.set_defaults(func=cmd_register)

    p = sub.add_parser("revoke-key", help="吊销一个公钥")
    p.add_argument("--publishers", required=True)
    p.add_argument("--fingerprint", required=True)
    p.add_argument("--reason", default="")
    p.add_argument("--at", default="")
    p.set_defaults(func=cmd_revoke_key)

    p = sub.add_parser("revoke-plugin", help="吊销某个插件的指定版本及以下")
    p.add_argument("--publishers", required=True)
    p.add_argument("--id", required=True)
    p.add_argument("--max-version-code", type=int, required=True)
    p.add_argument("--reason", default="")
    p.add_argument("--at", default="")
    p.set_defaults(func=cmd_revoke_plugin)

    p = sub.add_parser("unrevoke", help="撤销吊销（误操作时用）")
    p.add_argument("--publishers", required=True)
    p.add_argument("--fingerprint", default=None)
    p.add_argument("--plugin", default=None)
    p.set_defaults(func=cmd_unrevoke)

    p = sub.add_parser("sign", help="用根私钥给名单签名")
    p.add_argument("--publishers", required=True)
    p.add_argument("--key", required=True)
    p.add_argument("--out", default=None)
    p.set_defaults(func=cmd_sign)

    p = sub.add_parser("verify", help="用根公钥校验名单签名")
    p.add_argument("--publishers", required=True)
    p.add_argument("--roots", required=True)
    p.add_argument("--signature", default=None)
    p.set_defaults(func=cmd_verify)

    args = parser.parse_args()
    args.func(args)


if __name__ == "__main__":
    main()
