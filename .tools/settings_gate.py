#!/usr/bin/env python3
"""设置域分层门（settings_gate）。

口径（skill/review/refactor-plan-20261123.md §3.2 三条不变量 / §5-P0）：
  S1 UI 只读：判定域内路径含 `ui/` 段、且含 `@Composable` 的文件，出现设置对象符号
     （`*SettingsState`、`*SettingsStore`）即命中（按行计数）。P3 完成后主题/玻璃已由
     `ThemeSettingsStore` / `GlassSettingsStore` 接管；原过渡名（`AppThemeState` /
     `LiquidGlassState`）与无后缀旧单例（`HomeSettings` / `MusicSettings` /
     `Anime4kSettings`）已在仓库内清零，但符号集仍保留这 5 个旧名：通配符看不见它们，
     保留是为了旧名回归时门禁不失明（2026-11-24 审查 P1-2）。
     不含 `SettingsGroup`：`ui/components/SettingsGroup.kt` 已有同名卡片容器 Composable，
     纳入符号集会把每个用卡片容器的页面误判成引用设置对象；P1 的状态容器在 shared/core
     且为 `internal`，跨模块不可见，无需由本门禁拦截。
  S2 单一写入口：判定域内除 `osc/data/settings/**`、`util/KVKeys.kt`（常量定义）、
     `util/kv/KVKeySpec.kt`（类型登记）外，出现 `KVKeys.<设置键>` 即命中（按行计数）。
     设置键名单从 `osc/data/settings/SettingsKeys.kt` 解析，逐个回查 `util/KVKeys.kt`
     是否真有该常量：拼错会让判定口径静默缩小，按 FAIL 处理。反向校验：`data/settings`
     内 store 的 `KV.put/delete(KVKeys.<键>)` 写点必须都在名单里，防止新增 store 键
     未登记导致判定面静默缩小（只查写点，不查 `get`/`contains`，避免读非设置键被误判）。
  S3 复杂键登记：设置键中带复杂类型证据者（`KV.get<T>` 泛型非标量，或
     `KV.get(K, JsonArray())` 这类容器默认值）必须在 `KVKeySpec` 出现
     `register(KVKeys.<键>`；无基线，直接 FAIL。
- S1/S2 基线 `.tools/settings_baseline.json` 只允许下调（`--update` 拒绝上调，
  新增命中文件即 FAIL），首冻加 `--accept-new`。
- 口径扩容只能整体重冻：往 `SettingsKeys.ALL` 加键会扩大 S2 判定面，而 `--update` 拒绝上调，
  故扩容需删 `settings_baseline.json` 后 `--update --accept-new` 重冻，并由人工记录前后数字
  （2026-11-23 P0.5 补入 6 个原字面量键：s1 102→148、s2 188→200）。

用法：
  python .tools/settings_gate.py                        # 校验（exit 0 = PASS）
  python .tools/settings_gate.py --detail               # 逐条打印
  python .tools/settings_gate.py --update --accept-new  # 首冻基线
  python .tools/settings_gate.py --update               # 下调基线
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _source  # noqa: E402

BASELINE = Path(__file__).resolve().parent / "settings_baseline.json"
CORE = (
    _source.REPO_ROOT
    / "shared"
    / "core"
    / "src"
    / "jvmSharedMain"
    / "kotlin"
    / "com"
    / "github"
    / "avbox"
    / "osc"
)
SETTINGS_KEYS_FILE = CORE / "data" / "settings" / "SettingsKeys.kt"
KV_KEYS_FILE = CORE / "util" / "KVKeys.kt"
KV_KEY_SPEC_FILE = CORE / "util" / "kv" / "KVKeySpec.kt"
EXEMPT_MARKER = "/data/settings/"
EXEMPT_SUFFIXES = ("util/KVKeys.kt", "util/kv/KVKeySpec.kt")
SECTIONS = ("s1", "s2")

COMPOSABLE_RE = re.compile(r"@Composable\b")
SETTINGS_SYMBOL_RE = re.compile(
    r"\b(?:[A-Z]\w*Settings(?:State|Store)"
    r"|AppThemeState|LiquidGlassState|HomeSettings|MusicSettings|Anime4kSettings)\b"
)
KEY_REF_RE = re.compile(r"\bKVKeys\.([A-Z][A-Z0-9_]*)\b")
KV_CALL_KEY_RE = re.compile(
    r"\bKV\s*\.\s*(get|put|delete|contains)\b[^(\n]*\(\s*KVKeys\.([A-Z][A-Z0-9_]*)"
)
CONST_VAL_RE = re.compile(r"\bconst\s+val\s+([A-Z][A-Z0-9_]*)\b")
REGISTER_RE = re.compile(r"\bregister\s*\(\s*KVKeys\.([A-Z][A-Z0-9_]*)\b")
GENERIC_GET_RE = re.compile(r"\bKV\s*\.\s*get\s*<([^;{}\n]*?)>\s*\(\s*KVKeys\.([A-Z][A-Z0-9_]*)\b")
COMPLEX_DEFAULT_RE = re.compile(
    r"\bKV\s*\.\s*get\s*\(\s*KVKeys\.([A-Z][A-Z0-9_]*)\s*,\s*"
    r"(?:JsonArray|JsonObject|JsonPrimitive|HashMap|LinkedHashMap|TreeMap|ArrayList|LinkedList"
    r"|mutableMapOf|mapOf|hashMapOf|arrayListOf|mutableListOf|listOf)\b"
)
SCALAR_TYPES = {
    "int",
    "long",
    "short",
    "byte",
    "char",
    "boolean",
    "float",
    "double",
    "string",
}


def read_projection(path):
    return _source.code_projection(path.read_text(encoding="utf-8", errors="replace"))


def store_written_keys():
    refs = set()
    for path in (CORE / "data" / "settings").rglob("*.kt"):
        if path.name == "SettingsKeys.kt":
            continue
        for op, key in KV_CALL_KEY_RE.findall(read_projection(path)):
            if op in ("put", "delete"):
                refs.add(key)
    return refs


def load_setting_keys():
    if not SETTINGS_KEYS_FILE.is_file():
        return None, "缺少键名单 " + SETTINGS_KEYS_FILE.relative_to(_source.REPO_ROOT).as_posix()
    if not KV_KEYS_FILE.is_file():
        return None, "缺少 " + KV_KEYS_FILE.relative_to(_source.REPO_ROOT).as_posix()
    names = set(KEY_REF_RE.findall(read_projection(SETTINGS_KEYS_FILE)))
    if not names:
        return None, "SettingsKeys.ALL 解析为空"
    declared = set(CONST_VAL_RE.findall(read_projection(KV_KEYS_FILE)))
    unknown = sorted(names - declared)
    if unknown:
        return None, "SettingsKeys 引用了 KVKeys 中不存在的常量: " + ", ".join(unknown)
    missing = sorted(store_written_keys() - names)
    if missing:
        return None, "设置 store 写点未登记进 SettingsKeys.ALL: " + ", ".join(missing)
    return sorted(names), None


def is_ui(rel_path):
    return "ui" in Path(rel_path).parts


def is_exempt(rel_path):
    return EXEMPT_MARKER in "/" + rel_path or rel_path.endswith(EXEMPT_SUFFIXES)


def collect(key_re):
    s1 = {}
    s2 = {}
    composable_files = 0
    for path in _source.iter_source_files():
        rel_path = _source.rel(path)
        projection = read_projection(path)
        lines = projection.splitlines()
        if is_ui(rel_path) and COMPOSABLE_RE.search(projection):
            composable_files += 1
            hit_lines = [lineno for lineno, line in enumerate(lines, 1) if SETTINGS_SYMBOL_RE.search(line)]
            if hit_lines:
                s1[rel_path] = hit_lines
        if not is_exempt(rel_path):
            hit_lines = [lineno for lineno, line in enumerate(lines, 1) if key_re.search(line)]
            if hit_lines:
                s2[rel_path] = hit_lines
    return composable_files, s1, s2


def registered_keys():
    if not KV_KEY_SPEC_FILE.is_file():
        return set()
    return set(REGISTER_RE.findall(read_projection(KV_KEY_SPEC_FILE)))


def is_scalar(type_text):
    return re.sub(r"\s+", "", type_text).rstrip("?").lower() in SCALAR_TYPES


def detect_complex(key_set):
    found = {}
    for path in _source.iter_source_files():
        rel_path = _source.rel(path)
        projection = read_projection(path)
        for match in GENERIC_GET_RE.finditer(projection):
            key = match.group(2)
            if key in key_set and not is_scalar(match.group(1)):
                found.setdefault(key, rel_path)
        for match in COMPLEX_DEFAULT_RE.finditer(projection):
            key = match.group(1)
            if key in key_set:
                found.setdefault(key, rel_path)
    return found


def load_baseline():
    if not BASELINE.is_file():
        return {}
    return json.loads(BASELINE.read_text(encoding="utf-8"))


def main():
    parser = argparse.ArgumentParser(description="设置域分层门")
    parser.add_argument("--detail", action="store_true", help="逐条打印命中行")
    parser.add_argument("--update", action="store_true", help="下调基线")
    parser.add_argument("--accept-new", action="store_true", help="基线缺失时允许首冻")
    args = parser.parse_args()

    keys, error = load_setting_keys()
    if keys is None:
        print(f"settings_gate: FAIL {error}")
        return 1

    key_re = re.compile(r"\bKVKeys\.(?:" + "|".join(keys) + r")\b")
    composable_files, s1, s2 = collect(key_re)
    complex_keys = detect_complex(set(keys))
    unregistered = sorted(set(complex_keys) - registered_keys())
    hits = {"s1": s1, "s2": s2}
    counts = {section: sum(len(v) for v in hits[section].values()) for section in SECTIONS}

    print(
        f"settings_gate: keys={len(keys)} composable_files={composable_files} "
        f"s1={counts['s1']} s2={counts['s2']} "
        f"s3_complex={len(complex_keys)} s3_unregistered={len(unregistered)}"
    )

    if args.detail:
        for section in SECTIONS:
            for rel_path in sorted(hits[section]):
                raw = (_source.REPO_ROOT / rel_path).read_text(encoding="utf-8", errors="replace").splitlines()
                for lineno in hits[section][rel_path]:
                    text = raw[lineno - 1].strip() if lineno - 1 < len(raw) else ""
                    print(f"  [{section}] {rel_path}:{lineno}  {text}")
        for key in sorted(complex_keys):
            state = "unregistered" if key in unregistered else "registered"
            print(f"  [s3] {key} complex {state} ({complex_keys[key]})")
        print("  [s3] keys=" + ", ".join(keys))

    if args.update:
        data = load_baseline()
        for section in SECTIONS:
            base = data.get(section)
            if base is None:
                if args.accept_new:
                    continue
                print(f"FAIL 缺少基线节 {section}，首冻请加 --update --accept-new")
                return 1
            if counts[section] > base.get("total", 0):
                print(f"FAIL 基线只允许下调：[{section}] 当前 {counts[section]} > 基线 {base.get('total', 0)}")
                return 1
            for rel_path, lines in hits[section].items():
                allowed = base.get("files", {}).get(rel_path, 0)
                if len(lines) > allowed:
                    print(f"FAIL 基线只允许下调：[{section}] {rel_path} 当前 {len(lines)} > 基线 {allowed}")
                    return 1
        for section in SECTIONS:
            data[section] = {
                "total": counts[section],
                "files": {rel_path: len(lines) for rel_path, lines in sorted(hits[section].items())},
            }
        BASELINE.write_text(
            json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n"
        )
        print(f"BASELINE UPDATED: s1={counts['s1']} s2={counts['s2']}")
        return 0

    data = load_baseline()
    if not data:
        print("FAIL 缺少基线 settings_baseline.json，首冻请加 --update --accept-new")
        return 1

    problems = []
    for section in SECTIONS:
        base = data.get(section)
        if base is None:
            problems.append(f"[{section}] 基线缺该节，首冻请加 --update --accept-new")
            continue
        for rel_path, lines in sorted(hits[section].items()):
            allowed = base.get("files", {}).get(rel_path)
            if allowed is None:
                problems.append(f"[{section}] 新增命中文件 {rel_path}（{len(lines)} 处）")
            elif len(lines) > allowed:
                problems.append(f"[{section}] {rel_path} 当前 {len(lines)} > 基线 {allowed}")
        if counts[section] > base.get("total", 0):
            problems.append(f"[{section}] 总数 {counts[section]} > 基线 {base.get('total', 0)}")
    if unregistered:
        problems.append("[s3] 复杂设置键未在 KVKeySpec 登记: " + ", ".join(unregistered))

    if problems:
        print("FAIL")
        for item in problems:
            print(f"  - {item}")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
