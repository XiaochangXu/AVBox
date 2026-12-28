#!/usr/bin/env python3
"""包循环门（pkg_cycles）：只看 import 行。

口径见 `_graph.py`：节点 = 判定域内的 `package`；边 = `import` 行；父子包之间不计；
「环簇」= 节点数 ≥ 2 的 SCC；「互导对」= 双向边对。
FQN 全限定名挖出来的回边本工具看不见，那种环只能看 `scc_full.py`。

用法：
  python .tools/pkg_cycles.py            # 校验（exit 0 = PASS）
  python .tools/pkg_cycles.py --detail   # 打印互导对与环簇成员
  python .tools/pkg_cycles.py --update   # 下调基线（首冻加 --accept-new）
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import _graph  # noqa: E402

SECTION = "pkg_cycles"
INCLUDE_FQN = False
KEYS = ("mutual", "clusters", "cyclic_nodes", "largest", "pairs")


def main():
    parser = argparse.ArgumentParser(description="包循环门（import 口径）")
    parser.add_argument("--detail", action="store_true", help="打印互导对与环簇成员")
    parser.add_argument("--update", action="store_true", help="下调基线")
    parser.add_argument("--accept-new", action="store_true", help="基线缺失时允许首冻")
    args = parser.parse_args()

    summary = _graph.summarize(INCLUDE_FQN)
    print(
        f"pkg_cycles: packages={summary['packages']} edges={summary['edges']} "
        f"nested={summary['nested']} mutual={summary['mutual']} "
        f"clusters={summary['clusters']} cyclic={summary['cyclic_nodes']} "
        f"largest={summary['largest']}"
    )

    if args.detail:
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
