#!/usr/bin/env python3
"""裸非空断言门（null_assert_gate）。

口径（裸 `!!` 非空断言零容忍）：
- 判定域 = 共用底座的 `scan_roots()`（`app/src/main`、Chaquopy 源集 `app/src/python`、
  `shared/<mod>/src/<*Main>`）；测试源集不在域内，`libs/coui`、`quickjs` 等
  vendored 代码不在域内（历史口径为“只打印不计”，本脚本不扫也不计）；
- 判定 = 代码投影里的裸 `!!`（注释与字符串内不计）；
- 行级例外 = 本行或上一行注释里带 `// null-assert: keep <理由>`（兼容 `keep(理由)`，
  理由去空白后不少于 2 个字符）；字符串里的标记字样无效，出现 `null-assert: keep`
  但缺理由等格式不符直接 FAIL（含无违规行的孤立坏标记）；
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


def extract_reason(tail):
    tail = tail.split("*/", 1)[0].strip()
    if tail.startswith("(") and tail.endswith(")"):
        tail = tail[1:-1].strip()
    else:
        tail = tail.lstrip(":：").strip()
    return tail if len("".join(tail.split())) >= 2 else ""


def collect():
    per_file = {}
    format_errors = []
    for path in _source.iter_source_files():
        raw = path.read_text(encoding="utf-8", errors="replace")
        comments = _source.comment_projection(raw).splitlines()
        projection = _source.code_projection(raw).splitlines()
        rel_path = _source.rel(path)
        valid_lines = set()
        for idx, cline in enumerate(comments):
            start = 0
            while True:
                pos = cline.find(KEEP_MARKER, start)
                if pos < 0:
                    break
                if extract_reason(cline[pos + len(KEEP_MARKER):]):
                    valid_lines.add(idx + 1)
                else:
                    format_errors.append((rel_path, idx + 1))
                start = pos + len(KEEP_MARKER)
        hits = []
        for lineno, line in enumerate(projection, 1):
            if ASSERT in line and lineno not in valid_lines and (lineno - 1) not in valid_lines:
                hits.append(lineno)
        if hits:
            per_file[rel_path] = hits
    total = sum(len(v) for v in per_file.values())
    return per_file, total, format_errors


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

    per_file, total, format_errors = collect()
    baseline = load_baseline()
    print(f"null_assert_gate: hits={total} baseline={baseline} keep_format_errors={len(format_errors)}")
    if args.raw:
        print(f"  raw_literal={raw_total()} stripped={total}")

    if args.detail:
        for path in sorted(per_file):
            for line in per_file[path]:
                print(f"  {path}:{line}")

    for path, lineno in format_errors:
        print(f"  [keep格式] {path}:{lineno}  {KEEP_MARKER} 须附非空理由，如 keep 理由 或 keep(理由)")

    if args.update:
        if format_errors:
            print("FAIL 存在格式不符的 null-assert: keep 标记，拒绝更新基线")
            return 1
        if total > baseline:
            print(f"FAIL 基线只允许下调：当前 {total} > 基线 {baseline}")
            return 1
        if total == 0:
            print("BASELINE OMITTED: 判定域已归零，不需要基线文件")
            return 0
        BASELINE.write_text(
            json.dumps({"total": total, "files": per_file}, ensure_ascii=False, indent=2) + chr(10),
            encoding="utf-8",
            newline=chr(10),
        )
        print(f"BASELINE UPDATED: {total}")
        return 0

    if total > baseline or format_errors:
        print("FAIL")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
