# 上游 TVBoxOS 同步记录

> 只描述当前状态，每次同步原地覆盖；历史看 `git log`。

| 项 | 值 |
|---|---|
| 上游 | `github.com/q215613905/TVBoxOS` |
| 本地副本 | `示例文件/TVBoxOS`（不入库、只读） |
| 同步基线 | `main` `89ec1b75`（2026-11-11） |
| 同步方式 | 与上游无共同 git 历史：读 diff 后手工移植，不是 `git merge` |

核对（`git fetch --all --prune` 后）：

```bash
cd 示例文件/TVBoxOS && git fetch --all --prune
git log -5 origin/main
git log origin/main..origin/dev
```

## 移植注意

- `catvod.crawler.*` 改动落回本仓库前过 `javap -p -s` 符号守恒，签名不动
- `player/` 是 dkplayer fork，本仓库已移除且改 mpv/exo 双路径；HLS 逻辑先判断是否仍适用
- 上游 UI 全是 View/XML，本仓库 Compose，只取交互口径（如仅 TV 设备开放）不复刻布局
- 提交信息多是「fix bug / 微调」，以 diff 为准
