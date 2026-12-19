#!/usr/bin/env python3
"""同步 / 校验版本号，避免多处副本脱节。

版本号写在三个地方，历史上出现过脱节（版本文件停在旧版本，导致应用内更新永远不触发）：

  1. app/build.gradle.kts              —— 唯一权威来源
  2. docs/version.json                 —— 发布 Manifest：所有客户端唯一的更新源，见下
  3. app/release/output-metadata.json  —— 归档产物的元数据

关于 docs/version.json：它是**发布 Manifest** —— 机器字段由 CI 在发版时写回，
有两个消费者：

  ① 应用内更新：App 读 https://os233.github.io/WaterReminder/version.json 判断有没有新版本
     （比 versionCode），并取 apkUrl 与 sha256。这是所有版本的唯一更新源，不走 GitHub
     Releases API —— 未认证 API 只有 60 次/小时且配额按出口 IP 共享，被别人的请求用光后
     更新检查会静默失败。
  ② 官网（docs/assets/site.js）：首页与下载页**只**从它取「期望的 versionName」，再去
     GET /releases/tags/v<versionName> 证实这个版本真的存在（且挂着 .apk asset）才显示 ——
     查不到就显示「尚无可下载的安装包」并指向 Releases 页。**不得**在查不到 Release 时
     退回去显示清单里的版本号与 apkUrl：那是死链，而且那个版本并不存在。
     唯一的例外是更新日志页 —— API 失败或列表为空时读它渲染一条带「本站清单」标签的
     兜底记录。所以 changelog 要认真写，API 失败时官网直接拿它当更新说明显示。

⚠️ 字段结构是**兼容契约**：已发布的旧客户端按顶层字段反序列化这个文件，
   缺字段会被静默当成 0/null（表现为「永远没有更新」）。只能新增，
   不能改名、删字段，也不能把它们挪进嵌套对象。

用法：

    python scripts/sync_version.py                       # 默认只校验
    python scripts/sync_version.py --check               # 只校验，不写文件（CI 用）
    python scripts/sync_version.py --expect-tag v1.5.0   # 断言 tag 与 versionName 一致
    python scripts/sync_version.py --sha256 <hex>        # 同步并写入 APK 摘要（CI 发版用）

无参数执行只校验。机器字段由 CI 在 Release 上传并核验摘要之后用 --sha256 写回。
本地仅维护 changelog 和 forceUpdate。

只依赖标准库。
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE_FILE = ROOT / "app" / "build.gradle.kts"
VERSION_JSON = ROOT / "docs" / "version.json"
METADATA_JSON = ROOT / "app" / "release" / "output-metadata.json"


def rel(path: Path) -> str:
    """相对仓库根目录的路径，统一用正斜杠（Windows / Linux 输出一致）。"""
    try:
        return path.relative_to(ROOT).as_posix()
    except ValueError:
        return path.as_posix()


def read_source_version() -> tuple[int, str]:
    """从 app/build.gradle.kts 的 defaultConfig 里取 versionCode / versionName。"""
    text = GRADLE_FILE.read_text(encoding="utf-8")
    code = re.search(r"\bversionCode\s*=\s*(\d+)", text)
    name = re.search(r'\bversionName\s*=\s*"([^"]+)"', text)
    if not code or not name:
        sys.exit(f"[错误] 无法从 {rel(GRADLE_FILE)} 解析 versionCode / versionName")
    return int(code.group(1)), name.group(1)


def apk_file_name(version_name: str) -> str:
    return f"WaterReminder_v{version_name}_release.apk"


def official_apk_url(version_name: str) -> str:
    return f"https://github.com/os233/WaterReminder/releases/download/v{version_name}/{apk_file_name(version_name)}"


def load_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def dump_json(path: Path, data: dict) -> None:
    # newline="\n"：Windows 上文本模式默认会把 \n 写成 CRLF，而 .gitattributes 约定文本一律 LF。
    # 不加这个，每次同步后工作区副本都会变成 CRLF（入库虽会被规范化，但工作区与约定不一致）。
    with path.open("w", encoding="utf-8", newline="\n") as out:
        json.dump(data, out, indent=2, ensure_ascii=False)
        out.write("\n")


def cmd_sync(sha256: str) -> int:
    code, name = read_source_version()
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", name) or not 0 < code <= 2_147_483_647:
        sys.exit("[错误] 只有正式版本可以写回发布清单")
    vj = rel(VERSION_JSON)
    info = load_json(VERSION_JSON)
    changed: list[str] = []

    old_code = info.get("versionCode")
    if old_code is not None and code < int(old_code):
        sys.exit(
            f"[错误] {vj} 的 versionCode={old_code} 比源码的 {code} 还新，"
            "拒绝回退。请先确认 app/build.gradle.kts 的版本号。"
        )

    for key, value in (("versionCode", code), ("versionName", name)):
        if info.get(key) != value:
            changed.append(f"{vj}: {key} {info.get(key)!r} → {value!r}")
            info[key] = value

    url = info.get("apkUrl", "")
    new_url = official_apk_url(name)
    if new_url != url:
        changed.append(f"{vj}: apkUrl → {new_url}")
        info["apkUrl"] = new_url
    if info.get("sha256") != sha256:
        changed.append(f"{vj}: sha256 → {sha256}")
        info["sha256"] = sha256

    if changed:
        dump_json(VERSION_JSON, info)

    if METADATA_JSON.exists():
        meta = load_json(METADATA_JSON)
        elements = meta.get("elements") or []
        if elements:
            element = elements[0]
            meta_changed = False
            for key, value in (
                ("versionCode", code),
                ("versionName", name),
                ("outputFile", apk_file_name(name)),
            ):
                if element.get(key) != value:
                    changed.append(f"{rel(METADATA_JSON)}: {key} {element.get(key)!r} → {value!r}")
                    element[key] = value
                    meta_changed = True
            if meta_changed:
                dump_json(METADATA_JSON, meta)

    print(f"源码版本：versionCode={code} versionName={name}")
    if changed:
        print("已同步：")
        for line in changed:
            print("  -", line)
    else:
        print("版本号已经一致，无需改动。")
    return 0


def cmd_check() -> int:
    """校验不变量。注意：允许版本文件落后于源码（开发中版本号先升是正常的），
    但不允许它超前，也不允许 apkUrl 指向一个不存在的产物。"""
    code, name = read_source_version()
    vj = rel(VERSION_JSON)
    problems: list[str] = []

    info = load_json(VERSION_JSON)
    vj_code = info.get("versionCode")
    vj_name = info.get("versionName")
    apk_url = info.get("apkUrl", "")

    if type(vj_code) is not int or not 0 < vj_code <= 2_147_483_647:
        problems.append(f"{vj} 的 versionCode 非法：{vj_code!r}")
    elif vj_code > code:
        problems.append(
            f"{vj} 的 versionCode={vj_code} 比源码的 {code} 还新"
            "（多半是升了它却忘了升 app/build.gradle.kts）"
        )

    if not isinstance(vj_name, str) or not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", vj_name):
        problems.append(f"{vj} 的 versionName 非法（期望 x.y.z）")
    elif apk_url != official_apk_url(vj_name):
        problems.append("apkUrl 必须匹配官方仓库中对应正式版本的 HTTPS 下载地址")

    sha256 = info.get("sha256")
    if not isinstance(sha256, str) or not re.fullmatch(r"[0-9a-f]{64}", sha256):
        problems.append(f"{vj} 缺少有效的 SHA-256，客户端将拒绝应用内下载")

    if METADATA_JSON.exists():
        elements = load_json(METADATA_JSON).get("elements") or []
        if elements:
            element = elements[0]
            if element.get("versionCode") != vj_code or element.get("versionName") != vj_name:
                problems.append(
                    f"{rel(METADATA_JSON)} 的版本号（{element.get('versionCode')} / "
                    f"{element.get('versionName')}）与 {vj}（{vj_code} / {vj_name}）不一致"
                )

    print(f"源码版本：versionCode={code} versionName={name}")
    print(f"{vj}：versionCode={vj_code} versionName={vj_name}")

    if problems:
        print("\n[校验失败]")
        for p in problems:
            print("  -", p)
        return 1

    print("Manifest 校验通过。")
    return 0


def cmd_expect_tag(tag: str) -> int:
    _, name = read_source_version()
    expected = f"v{name}"
    if tag != expected:
        print(
            f"[错误] tag {tag} 与 app/build.gradle.kts 的 versionName {name} 不一致"
            f"（应为 {expected}），APK 文件名与 Release asset 会对不上。"
        )
        return 1
    print(f"tag {tag} 与 versionName {name} 一致。")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="同步 / 校验版本文件与源码版本号")
    parser.add_argument("--check", action="store_true", help="只校验不写文件")
    parser.add_argument("--expect-tag", metavar="TAG", help="断言 tag 与 versionName 一致")
    parser.add_argument(
        "--sha256",
        metavar="HEX",
        help="一并写入 version.json 的 APK 摘要（64 位小写十六进制；CI 在 Release 建好后用）",
    )
    args = parser.parse_args()

    if args.sha256 is not None and not re.fullmatch(r"[0-9a-f]{64}", args.sha256):
        sys.exit(f"[错误] --sha256 必须是 64 位小写十六进制：{args.sha256!r}")

    if args.expect_tag:
        return cmd_expect_tag(args.expect_tag)
    return cmd_check() if args.check or args.sha256 is None else cmd_sync(args.sha256)


if __name__ == "__main__":
    sys.exit(main())
