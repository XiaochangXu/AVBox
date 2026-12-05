#!/usr/bin/env python3
"""Composable 穿透门（ui_layer_gate）。

口径（skill/review/refactor-plan-20261025.md §10）：
- 判定对象 = 判定域内路径含 `ui/` 段、且内容含 `@Composable` 的 .kt / .java 文件；
- 违规 = import `com.github.avbox.osc.{api,base,data,sourcedata,net}.*`；
- 白名单按「被 import 的符号」判：`*ViewModel`（Composable 持有 VM 是常规形态）与 `AppBootstrap`
  （presentation 全局状态，包归属待定）；`ui/` 下并无含 `@Composable` 的 `*ViewModel` 文件，
  故文件名口径的白名单恒为空集，不作数；
- 基线 `.tools/ui_layer_baseline.json` 只允许下调（`--update` 拒绝上调，新增文件即 FAIL）。

用法：
  python .tools/ui_layer_gate.py            # 校验（exit 0 = PASS）
  python .tools/ui_layer_gate.py --detail   # 逐条打印
  python .tools/ui_layer_gate.py --update   # 下调基线
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "ui_layer_baseline.json"

IMPORT_RE = re.compile(
    r"^\s*import\s+com\.github\.avbox\.osc\.(?:api|base|data|sourcedata|net)\.([A-Za-z_][\w]*|\*)"
)
COMPOSABLE_RE = re.compile(r"@Composable\b")
WHITELIST_SYMBOLS = {"AppBootstrap"}


def is_ui_path(path):
    return "ui" in Path(path).parts


def is_whitelisted(symbol):
    return symbol in WHITELIST_SYMBOLS or symbol.endswith("ViewModel")


def collect():
    files = 0
    per_file = {}
    for path in _source.iter_source_files():
        if not is_ui_path(path.relative_to(_source.REPO_ROOT)):
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        if not COMPOSABLE_RE.search(_source.code_projection(text)):
            continue
        files += 1
        hits = []
        for lineno, line in enumerate(text.splitlines(), 1):
            match = IMPORT_RE.match(line)
            if match and not is_whitelisted(match.group(1)):
                hits.append(lineno)
        if hits:
            per_file[_source.rel(path)] = hits
    total = sum(len(v) for v in per_file.values())
    return files, per_file, total


def load_baseline():
    if not BASELINE.is_file():
        return {"total": 0, "files": {}}
    return json.loads(BASELINE.read_text(encoding="utf-8"))


def main():
    parser = argparse.ArgumentParser(description="Composable 穿透门")
    parser.add_argument("--detail", action="store_true", help="逐条打印违规行")
    parser.add_argument("--update", action="store_true", help="按当前结果下调基线")
    args = parser.parse_args()

    files, per_file, total = collect()
    baseline = load_baseline()
    base_total = baseline.get("total", 0)
    base_files = baseline.get("files", {})

    print(f"ui_layer_gate: composable_files={files} hits={total} baseline={base_total}")

    if args.detail:
        for path in sorted(per_file):
            for line in per_file[path]:
                print(f"  {path}:{line}")

    if args.update:
        if total > base_total:
            print(f"FAIL 基线只允许下调：当前 {total} > 基线 {base_total}")
            return 1
        for path, count in per_file.items():
            if count > base_files.get(path, 0):
                print(f"FAIL 基线只允许下调：{path} 当前 {count} > 基线 {base_files.get(path, 0)}")
                return 1
        BASELINE.write_text(
            json.dumps({"total": total, "files": per_file}, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
            newline="\n",
        )
        print(f"BASELINE UPDATED: {total}")
        return 0

    problems = []
    for path, lines in sorted(per_file.items()):
        allowed = base_files.get(path, 0)
        if path not in base_files:
            problems.append(f"新增违规文件 {path}（{len(lines)} 处）")
        elif len(lines) > allowed:
            problems.append(f"{path} 当前 {len(lines)} > 基线 {allowed}")
    if total > base_total:
        problems.append(f"总数 {total} > 基线 {base_total}")

    if problems:
        print("FAIL")
        for item in problems:
            print(f"  - {item}")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
