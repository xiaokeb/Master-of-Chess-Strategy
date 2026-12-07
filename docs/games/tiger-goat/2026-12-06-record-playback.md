# 老虎吃羊棋棋谱连续播放

正式棋谱和自动演局终局使用同一复盘页。可按 0.5×、1×、2×、4× 连续播放，播放中可暂停。播放按原生合法历史逐步恢复，每次跳吃和主动停跳各占一步。每步恢复后再开始该步的播放间隔。

手动前后步、跳到终局和离开应用前台会停止播放。回到前台后可继续手动使用，终局自动停止。复盘只读已有棋谱，活动对局及收藏原样保留。

`TigerGoatNavigationIntegrationTest#formalRecordPlaysAtDifferentRatesAndPausesBeforeChangingSteps` 从正式棋谱入口打开含转向连跳的原生棋谱，核对 0.5× 播至连跳中的手动暂停、应用暂停与恢复、手动回退、4× 播到终局，以及 Room 棋谱内容。

15 项 JVM、Pixel 7 Pro 模拟器 3 次仪器调用通过。100% 和 150% 字号完成触控，两张 150% 横屏图核查了连跳暂停和终局的速度控制。在大字号连跳状态可滚到速度栏。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备待验收。

[棋谱与交互规则](../../requirements/page-interactions.md) · [同回合连跳复盘](2026-12-05-auto-replay-capture-chain.md)
