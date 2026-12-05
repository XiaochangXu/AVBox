#!/usr/bin/env python3
"""包循环门（scc_full）：import 边 ∪ FQN 全限定名引用。

口径见 `_graph.py`。与 `pkg_cycles` 的唯一差别是把它看不见的 FQN 回边也算进来；
两者结论不一致时以本工具为准（历史上 `server → player` 这类回边就没有 import 行）。

用法：
  python .tools/scc_full.py            # 校验（exit 0 = PASS）
  python .tools/scc_full.py --detail   # 打印互导对、环簇成员与最大 SCC
  python .tools/scc_full.py --update   # 下调基线（首冻加 --accept-new）
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _graph  # noqa: E402

SECTION = "scc_full"
INCLUDE_FQN = True
KEYS = ("mutual", "clusters", "cyclic_nodes", "largest", "pairs")


def main():
    parser = argparse.ArgumentParser(description="包循环门（含 FQN 口径）")
    parser.add_argument("--detail", action="store_true", help="打印互导对、环簇与最大 SCC")
    parser.add_argument("--update", action="store_true", help="下调基线")
    parser.add_argument("--accept-new", action="store_true", help="基线缺失时允许首冻")
    args = parser.parse_args()

    summary = _graph.summarize(INCLUDE_FQN)
    print(
        f"scc_full: packages={summary['packages']} edges={summary['edges']} "
        f"nested={summary['nested']} mutual={summary['mutual']} "
        f"clusters={summary['clusters']} cyclic={summary['cyclic_nodes']} "
        f"largest={summary['largest']}"
    )

    if args.detail:
        print("  largest_scc: " + ", ".join(summary["largest_members"]))
        for source, target in summary["pairs"]:
            print(f"  pair: {source} <-> {target}")
        for members in summary["cluster_members"]:
            print("  cluster: " + ", ".join(members))

    result = _graph.enforce(SECTION, summary, args.accept_new)
    if result is False:
        return 1

    if args.update:
        _graph.save_section(SECTION, {key: summary[key] for key in KEYS})
        print(f"BASELINE UPDATED: {SECTION}")
        return 0

    if result is None:
        print(f"FAIL 缺少基线 {SECTION}，首冻请加 --update --accept-new")
        return 1

    print("PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
