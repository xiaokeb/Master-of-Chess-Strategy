# 兰州麻将点炮胡实战

第七课「自摸与点炮」加入一局项目自编固定牌墙。玩家先选择一张手牌打出。打掉唯一的筒牌后，下家摸打五万，玩家可以接这张弃牌胡牌。试打其他门的牌会保留三门，页面因此退回起手并提示重新选择。

玩家确认胡牌后，原生回合等待其余两席过牌并结算。底分为一分，无额外加番，只有点炮的 2 号席支付 3 分，四席净分为 `3, -3, 0, 0`。原生验收须核对付款座位；练习只写入原有课程掌握进度，不计正式战绩。第七课原选答、课程编号和存档格式沿用原实现。[项目桌规](rules.md)

设备用例为 `LanzhouMahjongLearningProductionInstrumentedTest#discardWinDrillChargesOnlyTheDiscarderAndPersistsTheCourse`。用隔离 Room 核对错选返回、合法认领、实际原生结算和课程进度写入，并使用 `mocsVisualToken` 收集 `drill-06-discard-claim.png` 和 `drill-07-discard-win.png`。

独立校验了 13 种不同的起手弃牌，只有打掉一筒才可用下家所打五万组成合法牌型。

2026-12-16，31 项集成 JVM 单测和 4 次 Pixel 7 Pro 模拟器仪器调用通过，含报听自摸及暗杠回归。100% 和 150% 字号均核对合法认领、计分和课程保存。Debug APK、测试 APK、Release Manifest 和 Lint 通过。Lint 有 0 项错误、25 条警告。证据目录为 `.build/lanzhou-discard-lesson-december1/pixel`，实体验收待执行。
