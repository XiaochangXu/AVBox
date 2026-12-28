#!/usr/bin/env python3
"""i18n 硬闸门（i18n_gate）。

口径（本 docstring 为唯一判定口径）：
- 判定对象 = 判定域内代码投影里的字符串字面量，且字面量含 CJK 字符；
  注释、字符字面量、`\\uXXXX` 转义写法不计（后者是历史登记的扫描盲区）。
- ui 层（相对路径含 `ui/` 段）= 硬闸门，未豁免命中须 0 处；
- 非 ui 层 = 对照基线按「文件路径 + 字面量文本」条目计数比对（多重集），行号不参与比对，
  代码移动行号不误报；任一条目当前次数超过基线允许次数即 FAIL（同文件删旧句换新句、
  复制同一串到新位置都算超基线，总数不增也会拦）；
- 豁免（标记须在注释内，字符串里的标记字样无效）：
  1. 带非空理由的 `i18n: keep`：兼容 `i18n: keep 理由`、`i18n: keep: 理由` 与
     `i18n: keep(理由)`，理由去空白后不少于 2 个字符；位置 = 字面量起始行上一行
     至收尾行下一行。带理由豁免不占基线，ui 层同样适用；
  2. 无理由/空理由的存量 `i18n: keep` 记入基线 `keep_legacy`（按文件 + 被豁免字面量
     计数冻结），在基线数量内继续豁免；新增或超基线数量的无理由 `keep` 直接 FAIL。
     给存量裸标记补写理由后，`--update` 会相应收缩基线；
  3. 日志上下文（LOG_HINT）整行豁免。
- 基线 `.tools/i18n_baseline.json` 只允许条目减少：`--update` 只写回当前已符合基线的
  非 ui 计数与存量裸 keep 计数（自然剔除已消除条目），存在超基线条目时拒绝更新；
  仅在基线文件不存在且加 `--accept-new` 时允许首冻。

用法：
  python .tools/i18n_gate.py            # 校验（exit 0 = PASS）
  python .tools/i18n_gate.py --detail   # 逐条打印
  python .tools/i18n_gate.py --update   # 收缩非 ui 与存量裸 keep 基线（首冻加 --accept-new）
"""

import argparse
from collections import Counter
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "i18n_baseline.json"
KEEP_MARKER = "i18n: keep"
LOG_HINT = re.compile(
    r"AppLog[.]|Log[.][dviwe]|printStackTrace|System[.]out|DebugLog|logger[.]|LogUtils"
)


def is_ui(path):
    return "ui" in Path(path).relative_to(_source.REPO_ROOT).parts


def extract_reason(tail):
    tail = tail.split("*/", 1)[0].strip()
    if tail.startswith("(") and tail.endswith(")"):
        tail = tail[1:-1].strip()
    else:
        tail = tail.lstrip(":：").strip()
    return tail if len("".join(tail.split())) >= 2 else ""


def collect():
    ui_hits = []
    non_ui = Counter()
    non_ui_lines = {}
    bare_keep = Counter()
    bare_lines = {}
    keep_reason = 0
    log_skipped = 0

    for path in _source.iter_source_files():
        raw = path.read_text(encoding="utf-8", errors="replace")
        raw_lines = raw.splitlines()
        comments = _source.comment_projection(raw).splitlines()
        rel_path = _source.rel(path)
        ui_file = "ui" in Path(rel_path).parts

        for literal in _source.string_literals(raw):
            if literal["kind"] == "char" or not _source.has_cjk(literal["value"]):
                continue
            start, end = literal["line"], literal["end"]
            lo = max(1, start - 1)
            hi = min(len(comments), end + 1)
            has_mark = False
            has_reason_mark = False
            for ln in range(lo, hi + 1):
                cline = comments[ln - 1]
                p = 0
                while True:
                    pos = cline.find(KEEP_MARKER, p)
                    if pos < 0:
                        break
                    has_mark = True
                    if extract_reason(cline[pos + len(KEEP_MARKER):]):
                        has_reason_mark = True
                    p = pos + len(KEEP_MARKER)

            value = literal["value"].strip()
            if has_reason_mark:
                keep_reason += 1
                continue
            if has_mark:
                bare_keep[(rel_path, value)] += 1
                bare_lines.setdefault((rel_path, value), start)
                continue

            line = raw_lines[start - 1] if start - 1 < len(raw_lines) else ""
            if LOG_HINT.search(line):
                log_skipped += 1
                continue
            if ui_file:
                ui_hits.append((rel_path, start, value))
            else:
                non_ui[(rel_path, value)] += 1
                non_ui_lines.setdefault((rel_path, value), start)

    return {
        "ui_hits": ui_hits,
        "non_ui": non_ui,
        "non_ui_lines": non_ui_lines,
        "bare_keep": bare_keep,
        "bare_lines": bare_lines,
        "keep_reason": keep_reason,
        "log_skipped": log_skipped,
    }


def over_limit(cur_counter, base_counter):
    return {
        key: (cur, base_counter.get(key, 0))
        for key, cur in cur_counter.items()
        if cur > base_counter.get(key, 0)
    }


def counter_to_nested(counter):
    nested = {}
    for path, text in sorted(counter):
        nested.setdefault(path, {})[text] = counter[(path, text)]
    return nested


def nested_to_counter(nested):
    result = Counter()
    for path, items in nested.items():
        for text, count in items.items():
            result[(path, text)] = int(count)
    return result


def load_baseline():
    if not BASELINE.is_file():
        return None, None
    data = json.loads(BASELINE.read_text(encoding="utf-8"))
    if "non_ui_items" not in data or "keep_legacy" not in data:
        return None, None
    return nested_to_counter(data["non_ui_items"]), nested_to_counter(data["keep_legacy"])


def write_baseline(non_ui, bare_keep):
    data = {
        "non_ui": sum(non_ui.values()),
        "non_ui_items": counter_to_nested(non_ui),
        "keep_legacy": counter_to_nested(bare_keep),
    }
    BASELINE.write_text(
        json.dumps(data, ensure_ascii=False, indent=2) + chr(10),
        encoding="utf-8",
        newline=chr(10),
    )


def main():
    parser = argparse.ArgumentParser(description="i18n 硬闸门")
    parser.add_argument("--detail", action="store_true", help="逐条打印")
    parser.add_argument("--update", action="store_true", help="收缩非 ui 与存量裸 keep 基线")
    parser.add_argument("--accept-new", action="store_true", help="基线文件缺失时允许首冻")
    args = parser.parse_args()

    first_freeze = args.accept_new and not BASELINE.is_file()
    base_non_ui, base_legacy = load_baseline()
    if base_non_ui is None and not first_freeze:
        print(f"FAIL 缺少基线 {BASELINE.name} 或基线非新格式，首冻请加 --update --accept-new")
        return 1
    if base_non_ui is None:
        base_non_ui, base_legacy = Counter(), Counter()

    cur = collect()
    over_non_ui = over_limit(cur["non_ui"], base_non_ui)
    over_bare = over_limit(cur["bare_keep"], base_legacy)
    cur_non_ui_total = sum(cur["non_ui"].values())
    base_non_ui_total = sum(base_non_ui.values())
    cur_bare_total = sum(cur["bare_keep"].values())
    base_bare_total = sum(base_legacy.values())

    print(
        f"i18n_gate: ui={len(cur['ui_hits'])} non_ui={cur_non_ui_total}/{base_non_ui_total} "
        f"excess={len(over_non_ui)} keep_reason={cur['keep_reason']} "
        f"bare_keep={cur_bare_total}/{base_bare_total} log={cur['log_skipped']}"
    )

    if args.detail:
        for path, lineno, value in cur["ui_hits"]:
            print(f"  [ui] {path}:{lineno}  {value}")
        for (path, value), count in sorted(cur["non_ui"].items()):
            allowed = base_non_ui.get((path, value), 0)
            print(f"  [non-ui] {path} ({count}/{allowed})  {value}")

    if args.update:
        if not first_freeze and (over_non_ui or over_bare):
            print("FAIL 存在超基线的非 ui 中文或无理由 i18n: keep，拒绝写入基线（基线只准减少不准新增/替换）：")
            for (path, value), (cnt, allowed) in sorted(over_non_ui.items()):
                print(f"  - [non-ui超基线] {path} 当前 {cnt} > 基线 {allowed}  {value}")
            for (path, value), (cnt, allowed) in sorted(over_bare.items()):
                print(f"  - [无理由keep超基线] {path} 当前 {cnt} > 基线 {allowed}  {value}（请补写理由）")
            return 1
        write_baseline(cur["non_ui"], cur["bare_keep"])
        print(f"BASELINE UPDATED: non_ui={cur_non_ui_total} bare_keep={cur_bare_total}")
        return 0

    problems = []
    if cur["ui_hits"]:
        problems.append(f"ui 层硬闸门须 0 处未豁免中文，当前 {len(cur['ui_hits'])} 处（加 --detail 查看）")
    for (path, value), (cnt, allowed) in sorted(over_non_ui.items()):
        lineno = cur["non_ui_lines"].get((path, value), 0)
        problems.append(f"非 ui 中文超基线 {path}:{lineno} 当前 {cnt} > 基线 {allowed}  {value}")
    for (path, value), (cnt, allowed) in sorted(over_bare.items()):
        lineno = cur["bare_lines"].get((path, value), 0)
        problems.append(
            f"无理由 i18n: keep 超基线 {path}:{lineno} 当前 {cnt} > 基线 {allowed}，请补写非空理由  {value}"
        )

    if problems:
        print("FAIL")
        for item in problems[:50]:
            print(f"  - {item}")
        if len(problems) > 50:
            print(f"  ... 另有 {len(problems) - 50} 条（加 --detail 查看）")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
