# 虎羊棋自动演局复盘主动停跳

从「中央还位」开局重放，原生引擎先执行老虎从 10 跳到 12。此时仍可从 12 跳到 2。测试主动结束连跳，再由羊方认输，将五步合法记录写入测试专用 Room 数据库。

复盘从正式自动演局终局打开。第 3 步显示老虎还可连跳，第 4 步显示轮到羊方。两步的虎、羊位置相同，已吃的羊保持移除，未吃的羊保留。倒退一步可回到虎方连跳状态。定位终局后可返回原演局，重新打开复盘从起始步开始。复盘期间活动档案不变且未生成收藏。

专项用例 `TigerGoatNavigationIntegrationTest#automaticReplayShowsVoluntaryStopAsItsOwnReversibleStep` 在 Pixel 7 Pro 的 100% 和 150% 字号各通过一次。已复核 150% 横屏的停跳、倒退、换手提示和完整棋盘。Debug 主 APK、测试 APK 和 Release 主清单构建通过，Lint 为 0 错误、25 警告。此次为设备回归，测试轨迹由固定合法动作构造。实体设备待验收。

已有转向连跳验证见[同回合连跳复盘](2026-12-05-auto-replay-capture-chain.md)。[本次证据清单](../../releases/manifests/v0.1.0-tiger-goat-chain-replay.1.json)
