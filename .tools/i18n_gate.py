#!/usr/bin/env python3
"""i18n 硬闸门（i18n_gate）。

口径（skill/avbox-i18n-spec.md §7-A + 附录 B）：
- 判定对象 = 判定域内代码投影里的字符串字面量，且字面量含 CJK 字符；
  注释、字符字面量、`\\uXXXX` 转义写法不计（后者是历史登记的扫描盲区）。
- ui 层（相对路径含 `ui/` 段）= 硬闸门，必须 0 处；
- 非 ui 层 = 对照基线，只允许下调（按文件逐条比对，总数并列）；
- 豁免：字面量起始行、上一行、跨行内部或其收尾的下一行带 `// i18n: keep`
  （跨行调用常把 keep 写在收尾行）；日志上下文（LOG_HINT）整行豁免。

用法：
  python .tools/i18n_gate.py            # 校验（exit 0 = PASS）
  python .tools/i18n_gate.py --detail   # 逐条打印
  python .tools/i18n_gate.py --update   # 下调非 ui 基线（首冻加 --accept-new）
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "i18n_baseline.json"
KEEP_MARKER = "i18n: keep"
LOG_HINT = re.compile(
    r"AppLog\.|Log\.[dviwe]|printStackTrace|System\.out|DebugLog|logger\.|LogUtils"
)


def is_ui(path):
    return "ui" in Path(path).relative_to(_source.REPO_ROOT).parts


def keep_marked(raw_lines, start, end=None):
    end = end or start
    lo = max(1, start - 1)
    hi = min(len(raw_lines), end + 1)
    return any(KEEP_MARKER in raw_lines[i - 1] for i in range(lo, hi + 1))


def collect():
    ui_hits = []
    non_ui_hits = []
    log_skipped = 0
    keep_skipped = 0
    for path in _source.iter_source_files():
        raw = path.read_text(encoding="utf-8", errors="replace")
        raw_lines = raw.splitlines()
        for literal in _source.string_literals(raw):
            if literal["kind"] == "char" or not _source.has_cjk(literal["value"]):
                continue
            lineno = literal["line"]
            if keep_marked(raw_lines, lineno, literal["end"]):
                keep_skipped += 1
                continue
            line = raw_lines[lineno - 1] if lineno - 1 < len(raw_lines) else ""
            if LOG_HINT.search(line):
                log_skipped += 1
                continue
            entry = (_source.rel(path), lineno, literal["value"].strip())
            (ui_hits if is_ui(path) else non_ui_hits).append(entry)
    return ui_hits, non_ui_hits, log_skipped, keep_skipped


def load_baseline():
    if not BASELINE.is_file():
        return 0, {}
    data = json.loads(BASELINE.read_text(encoding="utf-8"))
    return data.get("non_ui", 0), data.get("non_ui_files", {})


def main():
    parser = argparse.ArgumentParser(description="i18n 硬闸门")
    parser.add_argument("--detail", action="store_true", help="逐条打印")
    parser.add_argument("--update", action="store_true", help="下调非 ui 基线")
    parser.add_argument("--accept-new", action="store_true", help="基线文件缺失时允许首冻")
    args = parser.parse_args()

    ui_hits, non_ui_hits, log_skipped, keep_skipped = collect()
    baseline, base_files = load_baseline()
    first_freeze = args.accept_new and not BASELINE.is_file()
    file_counts = {}
    for path, _, _ in non_ui_hits:
        file_counts[path] = file_counts.get(path, 0) + 1
    print(
        f"i18n_gate: ui={len(ui_hits)} non_ui={len(non_ui_hits)}/{baseline} "
        f"keep={keep_skipped} log={log_skipped}"
    )

    if args.detail:
        for path, lineno, value in ui_hits:
            print(f"  [ui] {path}:{lineno}  {value}")
        for path, lineno, value in non_ui_hits:
            print(f"  [non-ui] {path}:{lineno}  {value}")

    if args.update:
        if len(non_ui_hits) > baseline and not first_freeze:
            print(f"FAIL 基线只允许下调：当前 {len(non_ui_hits)} > 基线 {baseline}")
            return 1
        for path, count in file_counts.items():
            allowed = len(base_files.get(path, []))
            if count > allowed and not first_freeze:
                print(f"FAIL 基线只允许下调：{path} 当前 {count} > 基线 {allowed}")
                return 1
        ui_by_file = {}
        for path, lineno, _ in ui_hits:
            ui_by_file.setdefault(path, []).append(lineno)
        non_ui_by_file = {}
        for path, lineno, _ in non_ui_hits:
            non_ui_by_file.setdefault(path, []).append(lineno)
        BASELINE.write_text(
            json.dumps(
                {
                    "non_ui": len(non_ui_hits),
                    "ui": ui_by_file,
                    "non_ui_files": non_ui_by_file,
                },
                ensure_ascii=False,
                indent=2,
            )
            + "\n",
            encoding="utf-8",
            newline="\n",
        )
        print(f"BASELINE UPDATED: non_ui={len(non_ui_hits)}")
        return 0

    if ui_hits:
        print(f"FAIL ui 层硬闸门须 0 处，当前 {len(ui_hits)} 处")
        return 1
    if len(non_ui_hits) > baseline:
        print(f"FAIL 非 ui 层 {len(non_ui_hits)} > 基线 {baseline}")
        return 1
    for path, count in sorted(file_counts.items()):
        allowed = len(base_files.get(path, []))
        if count > allowed:
            print(f"FAIL 非 ui 层 {path} 当前 {count} > 基线 {allowed}")
            return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
