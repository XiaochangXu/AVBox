#!/usr/bin/env python3
"""裸非空断言门（null_assert_gate）。

口径（skill/avbox-code-review-spec.md「空安全与非空断言」）：
- 判定域 = 共用底座的 `scan_roots()`（`app/src/main`、Chaquopy 源集 `app/src/python`、
  `shared/<mod>/src/<*Main>`）；测试源集不在域内，`libs/backdrop`、`quickjs` 等
  vendored 代码不在域内（历史口径为“只打印不计”，本脚本不扫也不计）；
- 判定 = 代码投影里的裸 `!!`（注释与字符串内不计）；
- 行级例外 = 本行或上一行带 `// null-assert: keep` 并登记理由；
- 存量已归零：无基线时按 0 容忍；`--update` 只允许下调，并会按需重建基线文件。

用法：
  python .tools/null_assert_gate.py            # 校验（exit 0 = PASS）
  python .tools/null_assert_gate.py --detail   # 逐条打印命中行
  python .tools/null_assert_gate.py --raw      # 同时输出「字面量 / 剥离后」两套计数
  python .tools/null_assert_gate.py --update   # 下调基线（无基线时按当前值重建）
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "null_assert_baseline.json"
KEEP_MARKER = "null-assert: keep"
ASSERT = "!!"


def has_keep(raw_lines, lineno):
    same = raw_lines[lineno - 1] if 0 <= lineno - 1 < len(raw_lines) else ""
    prev = raw_lines[lineno - 2] if lineno - 2 >= 0 else ""
    return KEEP_MARKER in same or KEEP_MARKER in prev


def collect():
    per_file = {}
    for path in _source.iter_source_files():
        raw = path.read_text(encoding="utf-8", errors="replace")
        raw_lines = raw.splitlines()
        projection = _source.code_projection(raw).splitlines()
        hits = []
        for lineno, line in enumerate(projection, 1):
            if ASSERT in line and not has_keep(raw_lines, lineno):
                hits.append(lineno)
        if hits:
            per_file[_source.rel(path)] = hits
    total = sum(len(v) for v in per_file.values())
    return per_file, total


def raw_total():
    count = 0
    for path in _source.iter_source_files():
        count += path.read_text(encoding="utf-8", errors="replace").count(ASSERT)
    return count


def load_baseline():
    if not BASELINE.is_file():
        return 0
    return json.loads(BASELINE.read_text(encoding="utf-8")).get("total", 0)


def main():
    parser = argparse.ArgumentParser(description="裸非空断言门")
    parser.add_argument("--detail", action="store_true", help="逐条打印命中行")
    parser.add_argument("--raw", action="store_true", help="输出字面量 / 剥离后两套计数")
    parser.add_argument("--update", action="store_true", help="下调基线")
    args = parser.parse_args()

    per_file, total = collect()
    baseline = load_baseline()
    print(f"null_assert_gate: hits={total} baseline={baseline}")
    if args.raw:
        print(f"  raw_literal={raw_total()} stripped={total}")

    if args.detail:
        for path in sorted(per_file):
            for line in per_file[path]:
                print(f"  {path}:{line}")

    if args.update:
        if total > baseline:
            print(f"FAIL 基线只允许下调：当前 {total} > 基线 {baseline}")
            return 1
        if total == 0:
            print("BASELINE OMITTED: 判定域已归零，不需要基线文件")
            return 0
        BASELINE.write_text(
            json.dumps({"total": total, "files": per_file}, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
            newline="\n",
        )
        print(f"BASELINE UPDATED: {total}")
        return 0

    if total > baseline:
        print("FAIL")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
