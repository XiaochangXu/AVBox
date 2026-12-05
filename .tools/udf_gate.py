#!/usr/bin/env python3
"""单向数据流门（udf_gate）。

口径（AGENTS.md「单向数据流（UDF）」+ skill/review/refactor-plan-20261024.md §3.3）：
  r1  EventBus：`EventBus.getDefault().post*` / `@Subscribe`
  r2  public `MutableStateFlow` / `MutableState` / `mutableStateOf` 暴露
      （同 `= Mutable*` 声明、显式类型声明与 `by lazy { Mutable* }` 三种形态；
      `PlayerUiState` / `MusicPlayerState` 状态容器豁免）
  r3  `ui/` 内对 `*.value =` 的直写（含 `vm.editTarget.value =` 这类带限定符的接收者；
      同文件自有属性与 `this.` 不计），以及对 `XxxStore.<prop> =` 的属性直写
      （仅认首字母大写的 `*Store` 对象接收者；设置域唯一写入口是 store setter）
  r4  `@Suppress("UNUSED_EXPRESSION")`（revision hack）
  r5  `override var`（Host 可变属性模式）
  r6  `App.getVodInfo` / `App.setVodInfo` 全局单槽
  r7  `ui/` 内 `scheduler.set*` / `scheduler.mark*` 直接调度（含 `scheduler?.`）
  r8  public `MutableSharedFlow` / `MutableSharedFlow` 暴露
- 判定域 = `app/src/main`、`app/src/python`、`shared/<mod>/src/<*Main>`；
  注释与字符串内不计；行级例外 = 本行或上一行 `// udf: keep(<规则>)` 并登记理由；
- 基线 `.tools/udf_baseline.json` 只允许下调（`--update` 拒绝上调）。

用法：
  python .tools/udf_gate.py            # 校验（exit 0 = PASS）
  python .tools/udf_gate.py --detail   # 逐条打印
  python .tools/udf_gate.py --update   # 下调基线
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "udf_baseline.json"
KEEP_MARKER = "udf: keep"
STATE_CONTAINERS = {"PlayerUiState", "MusicPlayerState"}

RULES = {
    "r1": "EventBus",
    "r2": "public mutable state exposure",
    "r3": "ui writes other object's .value or Store prop",
    "r4": "UNUSED_EXPRESSION hack",
    "r5": "override var",
    "r6": "App vodInfo global slot",
    "r7": "ui direct scheduler call",
    "r8": "public MutableSharedFlow",
}

EVENTBUS_RE = re.compile(r"EventBus\s*\.\s*getDefault\s*\(\s*\)\s*\.\s*post\w*\s*\(|@Subscribe\b")
DECL_RE = re.compile(
    r"^\s*(?P<mods>(?:(?:public|internal|private|protected|override|lateinit)\s+)*)"
    r"(?:val|var)\s+(?P<name>\w+)[^=\n]*=\s*"
    r"(?P<kind>mutableStateOf|MutableState|MutableStateFlow|MutableSharedFlow)\b"
)
TYPED_DECL_RE = re.compile(
    r"^\s*(?P<mods>(?:(?:public|internal|private|protected|override|lateinit)\s+)*)"
    r"(?:val|var)\s+(?P<name>\w+)\s*:\s*"
    r"(?P<kind>mutableStateOf|MutableState|MutableStateFlow|MutableSharedFlow)\b"
)
LAZY_DECL_RE = re.compile(
    r"^\s*(?P<mods>(?:(?:public|internal|private|protected|override|lateinit)\s+)*)"
    r"(?:val|var)\s+(?P<name>\w+)[^=\n]*\bby\s+lazy\b"
)
LAZY_KIND_RE = re.compile(r"mutableStateOf|MutableState\b|MutableStateFlow|MutableSharedFlow")
UI_VALUE_WRITE_RE = re.compile(
    r"(?<![\w$])(?P<chain>(?:(?:this|[A-Za-z_]\w*)\s*\.\s*)*[A-Za-z_]\w*)\.value\s*=(?!=)"
)
UI_STORE_WRITE_RE = re.compile(
    r"(?<![\w$])(?P<recv>[A-Z]\w*Store)\s*\.\s*(?P<prop>[A-Za-z_]\w*)\s*=(?!=)"
)
SUPPRESS_RE = re.compile(r'@Suppress\s*\(\s*(?:[^)]*?)"UNUSED_EXPRESSION"')
OVERRIDE_VAR_RE = re.compile(r"\boverride\s+var\b")
APP_SLOT_RE = re.compile(r"\bApp\s*\.\s*(?:set|get)VodInfo\b")
SCHED_RE = re.compile(r"\bscheduler\s*\??\.\s*(?:set|mark)\w*")


def is_ui(path):
    return "ui" in Path(path).relative_to(_source.REPO_ROOT).parts


def keep_marked(raw_lines, lineno):
    same = raw_lines[lineno - 1] if 0 <= lineno - 1 < len(raw_lines) else ""
    prev = raw_lines[lineno - 2] if lineno - 2 >= 0 else ""
    return KEEP_MARKER in same or KEEP_MARKER in prev


def declared_properties(projection):
    return set(re.findall(r"\b(?:val|var)\s+([A-Za-z_]\w*)", projection))


def exposed_kind(line, lines, index):
    """返回声明行暴露的可变状态类型；private 声明返回 None。"""
    for pattern in (DECL_RE, TYPED_DECL_RE):
        match = pattern.search(line)
        if match and "private" not in match.group("mods"):
            return match.group("kind")
    lazy = LAZY_DECL_RE.search(line)
    if lazy and "private" not in lazy.group("mods"):
        ahead = " ".join(lines[index : index + 3])
        found = LAZY_KIND_RE.search(ahead)
        if found:
            return found.group(0)
    return None


def collect():
    hits = {rule: [] for rule in RULES}
    for path in _source.iter_source_files():
        raw = path.read_text(encoding="utf-8", errors="replace")
        raw_lines = raw.splitlines()
        projection = _source.code_projection(raw)
        lines = projection.splitlines()
        ui_file = is_ui(path)
        own_props = declared_properties(projection) if ui_file else set()

        for lineno, line in enumerate(lines, 1):
            if keep_marked(raw_lines, lineno):
                continue

            if EVENTBUS_RE.search(line):
                hits["r1"].append((path, lineno))

            decl = exposed_kind(line, lines, lineno - 1)
            if decl:
                container = Path(path).stem in STATE_CONTAINERS
                if decl == "MutableSharedFlow":
                    hits["r8"].append((path, lineno))
                elif not container:
                    hits["r2"].append((path, lineno))

            if ui_file:
                write = UI_VALUE_WRITE_RE.search(line)
                if write:
                    chain = re.sub(r"\s+", "", write.group("chain"))
                    recv = chain.split(".")[-1]
                    if not chain.startswith("this.") and recv not in own_props:
                        hits["r3"].append((path, lineno))
                if UI_STORE_WRITE_RE.search(line):
                    hits["r3"].append((path, lineno))
                if SCHED_RE.search(line):
                    hits["r7"].append((path, lineno))

            if SUPPRESS_RE.search(line):
                hits["r4"].append((path, lineno))
            if OVERRIDE_VAR_RE.search(line):
                hits["r5"].append((path, lineno))
            if APP_SLOT_RE.search(line):
                hits["r6"].append((path, lineno))

    return hits


def load_baseline():
    if not BASELINE.is_file():
        return {rule: 0 for rule in RULES}
    return json.loads(BASELINE.read_text(encoding="utf-8")).get("rules", {})


def main():
    parser = argparse.ArgumentParser(description="单向数据流门")
    parser.add_argument("--detail", action="store_true", help="逐条打印")
    parser.add_argument("--update", action="store_true", help="下调基线")
    args = parser.parse_args()

    hits = collect()
    counts = {rule: len(items) for rule, items in hits.items()}
    baseline = load_baseline()

    summary = " ".join(f"{rule}={counts[rule]}/{baseline.get(rule, 0)}" for rule in RULES)
    print(f"udf_gate: {summary}")

    if args.detail:
        for rule in RULES:
            for path, lineno in hits[rule]:
                print(f"  [{rule}] {_source.rel(path)}:{lineno}")

    if args.update:
        for rule in RULES:
            if counts[rule] > baseline.get(rule, 0):
                print(f"FAIL 基线只允许下调：{rule} 当前 {counts[rule]} > 基线 {baseline.get(rule, 0)}")
                return 1
        BASELINE.write_text(
            json.dumps({"rules": counts}, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
            newline="\n",
        )
        print(f"BASELINE UPDATED: {counts}")
        return 0

    failed = [rule for rule in RULES if counts[rule] > baseline.get(rule, 0)]
    if failed:
        print("FAIL " + ", ".join(f"{rule}({RULES[rule]})" for rule in failed))
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
