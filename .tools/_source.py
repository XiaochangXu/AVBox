#!/usr/bin/env python3
"""门禁脚本共用的源码扫描底座：源集枚举 + 注释/字符串状态机。

口径（与 skill 文档一致）：
- 判定域 = `app/src/main`、`app/src/python`、`shared/<mod>/src/<*Main>/`；
  测试源集（test / androidTest / androidUnitTest / commonTest / jvmTest / jvmSharedTest）
  与 vendored 目录（libs/、quickjs/、pyramid/）不在判定域。
- `code_projection`：注释与字符串字面量整体替换为空格，保留行号与列位。
- `comment_projection`：只保留注释文本，代码与字符串字面量替换为空格，保留行号与列位。
- `string_literals`：按出现顺序产出 (行号, 原始字面量内容, 引号形态)；
  不做 `\\uXXXX` 解码（已知扫描盲区：转义形式的中文按非 CJK 处理）。
"""

import re
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]

SOURCE_EXTS = (".kt", ".java")
TEST_SRC_DIRS = {
    "test",
    "androidTest",
    "androidUnitTest",
    "commonTest",
    "jvmTest",
    "jvmSharedTest",
    "desktopTest",
}
SKIP_DIR_NAMES = {"build", ".gradle", ".git", ".kotlin", "node_modules"}


def scan_roots():
    """返回判定域内的源码根目录（不存在的自动跳过）。"""
    roots = [REPO_ROOT / "app" / "src" / "main", REPO_ROOT / "app" / "src" / "python"]
    shared = REPO_ROOT / "shared"
    if shared.is_dir():
        for module in sorted(shared.iterdir()):
            src = module / "src"
            if not src.is_dir():
                continue
            for src_set in sorted(src.iterdir()):
                if src_set.is_dir() and src_set.name.endswith("Main"):
                    roots.append(src_set)
    return [r for r in roots if r.is_dir()]


def is_test_path(path):
    return any(part in TEST_SRC_DIRS for part in Path(path).parts)


def iter_source_files(roots=None):
    """按稳定顺序枚举判定域内的 .kt / .java 文件。"""
    seen = set()
    for root in roots or scan_roots():
        for path in sorted(root.rglob("*")):
            if path.suffix not in SOURCE_EXTS or not path.is_file():
                continue
            parts = set(path.parts)
            if parts & SKIP_DIR_NAMES or is_test_path(path):
                continue
            if path in seen:
                continue
            seen.add(path)
            yield path


def rel(path):
    return Path(path).resolve().relative_to(REPO_ROOT).as_posix()


def _scan(text):
    """单遍状态机，返回 (code_projection, comment_projection, literals)。

    literals: [{'line': int, 'end': int, 'value': str, 'kind': 'str'|'raw'|'char'}]
    """
    out = []
    com = []
    literals = []
    i = 0
    n = len(text)
    line = 1
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""

        if ch == "/" and nxt == "/":
            while i < n and text[i] != "\n":
                out.append(" ")
                com.append(text[i])
                i += 1
            continue

        if ch == "/" and nxt == "*":
            out.append("  ")
            com.append("/*")
            i += 2
            while i < n and not (text[i] == "*" and i + 1 < n and text[i + 1] == "/"):
                if text[i] == "\n":
                    out.append("\n")
                    com.append("\n")
                    line += 1
                else:
                    out.append(" ")
                    com.append(text[i])
                i += 1
            if i < n:
                out.append("  ")
                com.append("*/")
                i += 2
            continue

        if ch == '"' and text.startswith('"""', i):
            start_line = line
            start = i
            out.append("   ")
            com.append("   ")
            i += 3
            while i < n and not text.startswith('"""', i):
                if text[i] == "\n":
                    out.append("\n")
                    com.append("\n")
                    line += 1
                else:
                    out.append(" ")
                    com.append(" ")
                i += 1
            if i < n:
                out.append("   ")
                com.append("   ")
                i += 3
            literals.append({"line": start_line, "end": line, "value": text[start:i], "kind": "raw"})
            continue

        if ch in "\"'":
            quote = ch
            start_line = line
            start = i
            out.append(" ")
            com.append(" ")
            i += 1
            while i < n:
                c = text[i]
                if c == "\\" and i + 1 < n:
                    out.append("  ")
                    com.append("  ")
                    i += 2
                    continue
                if c == quote:
                    out.append(" ")
                    com.append(" ")
                    i += 1
                    break
                if c == "\n":
                    out.append("\n")
                    com.append("\n")
                    line += 1
                else:
                    out.append(" ")
                    com.append(" ")
                i += 1
            kind = "char" if quote == "'" else "str"
            literals.append({"line": start_line, "end": line, "value": text[start:i], "kind": kind})
            continue

        if ch == "\n":
            line += 1
            out.append(ch)
            com.append(ch)
        else:
            out.append(ch)
            com.append(" ")
        i += 1

    return "".join(out), "".join(com), literals


def code_projection(text):
    """去掉注释与字符串内容后的代码投影（保留换行与列位）。"""
    return _scan(text)[0]


def comment_projection(text):
    """只保留注释文本的投影，代码与字符串替换为空格（保留换行与列位）。"""
    return _scan(text)[1]


def string_literals(text):
    """按出现顺序返回字符串/字符字面量。"""
    return _scan(text)[2]


CJK_RE = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")


def has_cjk(value):
    return CJK_RE.search(value) is not None
