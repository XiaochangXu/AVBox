#!/usr/bin/env python3
"""COUI 本地 fork 同步比对（coui_sync）：只读，不修改任何文件。

背景：`libs/coui`、`libs/coui-material3`、`libs/coui-icons` 是 COUI-Kit 的源码级本地 fork，
上游更新不会自动进入本仓库。本工具输出两类清单，替代每次手工推断：

  [可整文件覆盖] 本地自上次同步以来从未改过该文件，直接拷上游版本即可；
  [需手工合并]   本地有定制，需按函数级对照上游改动。

用法：
  python .tools/coui_sync.py --tag v0.0.1-alpha22
      # 全量清点：每个模块本地与目标 tag 的差异分类
  python .tools/coui_sync.py --tag v0.0.1-alpha22 --baseline v0.0.1-alpha21
      # 只列上游在 baseline..tag 之间改动的文件，并判定可覆盖/需手改
  python .tools/coui_sync.py --tag v0.0.1-alpha22 --baseline v0.0.1-alpha21 --three-way
      # 额外给出每个需手改文件的三方合并冲突块数
  python .tools/coui_sync.py --tag v0.0.1-alpha22 --upstream <其它 clone 路径>

前置：上游 clone 默认取 `示例文件/COUI-Kit`（该目录被 `.gitignore` 排除，新机器需先 clone）：

  git clone https://github.com/ItosEO/COUI-Kit.git 示例文件/COUI-Kit

判定口径：
  same      字节完全一致（按 CRLF 归一化后）
  eol-only  仅行尾/空行差异，视为无定制
  drift     有实质内容差异，即本地定制
  missing   上游有、本地缺
  binary    二进制差异（按字节判等，不做三方合并）

按改动集判定（给 --baseline 时）分三态：
  已同步          本地内容已等于目标 tag，无需处理；
  可整文件覆盖     本地仍等于基线，说明从未改过，直接替换；
  需手工合并       本地既非基线也非目标，需函数级对照。
"""

import argparse
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODULES = ("coui", "coui-material3", "coui-icons")
DEFAULT_UPSTREAM = ROOT / "示例文件" / "COUI-Kit"


def run_git(repo, args):
    proc = subprocess.run(["git", "-C", str(repo), *args], capture_output=True)
    if proc.returncode != 0:
        detail = proc.stderr.decode("utf-8", "replace").strip()
        raise RuntimeError("git {} 失败：{}".format(" ".join(args), detail))
    return proc.stdout


def normalize(data):
    return data.decode("utf-8", "replace").replace("\r\n", "\n")


def classify(local_bytes, upstream_bytes):
    if local_bytes == upstream_bytes:
        return "same"
    local_text = normalize(local_bytes)
    upstream_text = normalize(upstream_bytes)
    if local_text == upstream_text or local_text.strip() == upstream_text.strip():
        return "eol-only"
    if "\x00" in local_text or "\x00" in upstream_text:
        return "binary"
    return "drift"


def tree_at_tag(upstream, ref, module):
    prefix = "{}/src/".format(module)
    raw = run_git(upstream, ["ls-tree", "-r", "--name-only", ref, "--", prefix])
    return sorted(p[len(prefix):] for p in normalize(raw).splitlines() if p.startswith(prefix))


def changed_between(upstream, baseline, ref, module):
    prefix = "{}/src/".format(module)
    raw = run_git(upstream, ["diff", "--name-only", baseline, ref, "--", prefix])
    return sorted(p[len(prefix):] for p in normalize(raw).splitlines() if p.startswith(prefix))


def local_tree(module):
    base = ROOT / "libs" / module / "src"
    if not base.is_dir():
        return []
    return sorted(p.relative_to(base).as_posix() for p in base.rglob("*") if p.is_file())


def local_bytes(module, rel):
    path = ROOT / "libs" / module / "src" / rel
    return None if not path.is_file() else path.read_bytes()


def blob_bytes(upstream, ref, module, rel):
    return run_git(upstream, ["show", "{}:{}/src/{}".format(ref, module, rel)])


def three_way_conflicts(ours, base, theirs):
    """返回 git merge-file 的冲突块数；0 表示可自动合并。"""
    with tempfile.TemporaryDirectory() as tmp:
        paths = []
        for name, data in (("ours", ours), ("base", base), ("theirs", theirs)):
            path = Path(tmp) / (name + ".tmp")
            path.write_bytes(normalize_bytes(data))
            paths.append(str(path))
        proc = subprocess.run(["git", "merge-file", "-p", "--diff3"] + paths, capture_output=True)
        merged = normalize(proc.stdout).splitlines()
        return sum(1 for line in merged if line.startswith("<<<<<<<"))


def normalize_bytes(data):
    return data.decode("utf-8", "replace").replace("\r\n", "\n").encode("utf-8")


def report_focus(upstream, tag, baseline):
    print("== 上游 {}..{} 的改动（判定依据 = 本地当前内容 vs 基线与目标）".format(baseline, tag))
    total_cover = 0
    total_manual = 0
    total_done = 0
    for module in MODULES:
        changed = changed_between(upstream, baseline, tag, module)
        if not changed:
            continue
        print("\n[{}] 改动 {} 个文件".format(module, len(changed)))
        for rel in changed:
            local = local_bytes(module, rel)
            if local is None:
                print("  上游新增        src/{}".format(rel))
                total_cover += 1
                continue
            theirs = blob_bytes(upstream, tag, module, rel)
            if normalize_bytes(local) == normalize_bytes(theirs):
                print("  已同步          src/{}".format(rel))
                total_done += 1
                continue
            try:
                base_bytes = blob_bytes(upstream, baseline, module, rel)
            except RuntimeError:
                base_bytes = None
            if base_bytes is not None and normalize_bytes(local) == normalize_bytes(base_bytes):
                print("  可整文件覆盖    src/{}".format(rel))
                total_cover += 1
            else:
                print("  需手工合并      src/{}".format(rel))
                total_manual += 1
    print(
        "\n小结：已同步 {} 个，可整文件覆盖 {} 个，需手工合并 {} 个".format(
            total_done, total_cover, total_manual
        )
    )


def report_three_way(upstream, tag, baseline):
    print("\n== 三方合并冲突统计（base={} ours=本地 theirs={}）".format(baseline, tag))
    for module in MODULES:
        for rel in changed_between(upstream, baseline, tag, module):
            local = local_bytes(module, rel)
            if local is None:
                continue
            try:
                base_bytes = blob_bytes(upstream, baseline, module, rel)
            except RuntimeError:
                continue
            if normalize_bytes(local) == normalize_bytes(base_bytes):
                continue
            theirs = blob_bytes(upstream, tag, module, rel)
            if normalize_bytes(local) == normalize_bytes(theirs):
                continue
            try:
                count = three_way_conflicts(local, base_bytes, theirs)
            except RuntimeError as error:
                print("  {:<38} 跳过（{}）".format(module + "/" + rel, error))
                continue
            verdict = "可自动合并" if count == 0 else "冲突 {} 块".format(count)
            print("  {:<52} {}".format(module + "/src/" + rel, verdict))


def report_inventory(upstream, tag):
    print("\n== 本地与 {} 的全量差异".format(tag))
    for module in MODULES:
        upstream_files = tree_at_tag(upstream, tag, module)
        local_files = local_tree(module)
        upstream_set = set(upstream_files)
        local_set = set(local_files)
        counts = {"same": 0, "eol-only": 0, "drift": 0, "binary": 0, "missing": 0}
        drifted = []
        for rel in upstream_files:
            local = local_bytes(module, rel)
            if local is None:
                counts["missing"] += 1
                continue
            kind = classify(local, blob_bytes(upstream, tag, module, rel))
            counts[kind] += 1
            if kind in ("drift", "binary"):
                drifted.append(rel)
        local_only = sorted(local_set - upstream_set)
        print(
            "\n[{}] 上游 {} 个 / 本地 {} 个：一致 {}，仅行尾 {}，内容偏差 {}，二进制 {}，本地缺失 {}，本地新增 {}".format(
                module,
                len(upstream_files),
                len(local_files),
                counts["same"],
                counts["eol-only"],
                counts["drift"],
                counts["binary"],
                counts["missing"],
                len(local_only),
            )
        )
        for rel in drifted:
            print("  内容偏差  src/{}".format(rel))
        for rel in local_only:
            print("  本地新增  src/{}".format(rel))


def main():
    # 输出被管道接管时 PowerShell 按 UTF-8 解码，这里对齐 Python 的管道默认编码（控制台直连保持原样）。
    if not sys.stdout.isatty():
        try:
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        except (AttributeError, ValueError):
            pass
    parser = argparse.ArgumentParser(description="COUI 本地 fork 与上游 tag 的差异分类（只读）")
    parser.add_argument("--tag", required=True, help="目标上游 tag 或 commit")
    parser.add_argument("--baseline", help="上次同步的上游 tag/commit；给出后按上游改动集判定")
    parser.add_argument("--three-way", action="store_true", help="统计需手改文件的三方冲突块数（需 --baseline）")
    parser.add_argument("--upstream", default=str(DEFAULT_UPSTREAM), help="上游 clone 路径")
    parser.add_argument("--inventory-only", action="store_true", help="只看全量差异，不按改动集判定")
    args = parser.parse_args()

    upstream = Path(args.upstream).resolve()
    if not (upstream / ".git").exists():
        print("FAIL 上游 clone 不存在：{}".format(upstream))
        print("     git clone https://github.com/ItosEO/COUI-Kit.git 示例文件/COUI-Kit")
        return 2

    try:
        run_git(upstream, ["rev-parse", "--verify", args.tag + "^{commit}"])
        if args.baseline:
            run_git(upstream, ["rev-parse", "--verify", args.baseline + "^{commit}"])
    except RuntimeError as error:
        print("FAIL {}".format(error))
        return 2

    print("coui_sync: upstream={} tag={} baseline={}".format(upstream, args.tag, args.baseline or "-"))
    if args.baseline and not args.inventory_only:
        report_focus(upstream, args.tag, args.baseline)
        if args.three_way:
            report_three_way(upstream, args.tag, args.baseline)
    report_inventory(upstream, args.tag)
    print("\n提示：可整文件覆盖 = 直接拷上游版本；需手工合并 = 先看上游改的函数再对照本地 hunk。")
    print("     回移后请更新 libs/coui/UPSTREAM.md 的同步锚点。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
