# 老虎吃羊棋残局成长奖励

现有简单篇每关首次通关计 1 星、10 积分。主线、随机和每日挑战共用同一通关记录。从任一入口重玩同一关，奖励总数保持原值。残局目录及完成界面显示本棋种累计星级和积分。

成长汇总直接读取已提交的通关前缀。未迁移的旧 v1 存档也可计入，单独打开成长页无需迁移存档。整包恢复以恢复后的进度为准，旧备份未包含残局时清除该项奖励。仅保存每日选题的 v2 记录计 0 星、0 积分。残局进度和整包备份沿用原格式。

验证覆盖旧记录、每日选题、首次通关、重玩、整包恢复、损坏记录和正式棋盘的奖励展示。对应测试为 `TigerGoatDailyEndgameTest`、`TigerGoatEndgameBackupInstrumentedTest#rewardObserverReadsLegacyAndTracksRestoreAndCommittedClears` 和 `TigerGoatEndgameInstrumentedTest#dailyOpensOutsideThemeAndSharesTheNativeFirstClear`。

2026-12-16，10 项 JVM 单测与 3 次 Pixel 7 Pro 模拟器仪器调用通过。双字号均从每日入口实际触控通关，并在个人中心核对 1 星、10 积分。独立 Room 测试核对旧 v1、整包恢复和重复通关。Debug APK、测试 APK、Release Manifest 和 Lint 通过。Lint 有 0 项错误、25 条警告。设备证据见 `.build/tiger-reward-december2/pixel`，实体验收待执行。
