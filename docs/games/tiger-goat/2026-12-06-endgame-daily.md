# 老虎吃羊棋残局每日挑战

残局目录可打开「每日挑战」。首次打开时以设备本地自然日和当时已经解锁的主线关卡确定当日题目。主题筛选只影响目录与随机挑战。当天再次打开仍使用原题，即使期间通关并解锁新题。换日后首次打开时按新的开放范围选题。进入残局后以打开时的日期展示，不影响正在作答的关卡。

每日挑战与主线共用原生胜负和首次通关进度。同一题从任一入口完成，只记录一次。仅保存最近一次选题日期和稳定关卡 ID。没有选过每日挑战的进度仍按已发布字节写入 `TGEP` v1。选题后用 v2 保存已通关前缀、ISO 日期、当日题 ID 和 CRC。即使零通关，已选题状态也随整包 v5 导出并恢复。旧 AtomicFile 只导入 v1，旧整包中无每日字段时恢复为未选题。

`TigerGoatDailyEndgameTest` 校验同日固定、跨日、v1 原字节、v2 以及拒绝无效日期和锁定题。`TigerGoatEndgameBackupInstrumentedTest` 覆盖旧档迁移后零通关导出、跨日整包往返、无效每日备份保护和 v2 文件来源限制。`TigerGoatEndgameInstrumentedTest#dailyOpensOutsideThemeAndSharesTheNativeFirstClear` 从正式模式页进入主题之外的每日题并用原生规则通关。

5 项 JVM、Pixel 7 Pro 模拟器 5 次仪器调用通过。实测 100% 和 150% 字号，检查了开局日期、棋盘和原生通关画面，结束后还原字号。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。日志、散列及截图索引见发布清单。实体设备待验收。

[主题与随机](2026-12-06-endgame-themed-random.md) · [整包备份](2026-12-06-endgame-backup.md)
