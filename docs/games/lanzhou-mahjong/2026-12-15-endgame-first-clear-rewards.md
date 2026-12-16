# 兰州麻将残局首通奖励

现有简单残局每关首次通关奖励 1 星、10 分。主线、主题和随机入口共用同一份有序通关进度，重玩沿用已保存的奖励。残局目录和结算页显示兰州麻将残局累计奖励，首页和个人中心汇总各棋种贡献。

终局通过引擎校验并成功写入 Room 后才更新累计奖励。保存失败时保留结算结果，玩家可以重试。奖励从已通关前缀计算，整包继续使用现有 LZEP 数据格式。打开残局或导出整包时可迁入有效旧档，首页只观察 Room。恢复整包后根据恢复的通关进度计算奖励，已通关关卡可继续重玩。

## 验收范围

- `LanzhouMahjongEndgameProgressCodecTest` 覆盖空进度至三关通关的奖励及旧载荷逐字节兼容。
- `productionFirstClearRewardsSurviveRetryReplayAndReachPlayerProfile` 通过正式界面和原生引擎覆盖结算保存失败、重试、主题随机重玩及首页和个人中心汇总。传入有效 `mocsVisualToken` 时采集残局结算与个人中心截图。
- `rewardObservationFollowsCommittedLegacyImportAndWholeBackupRestore` 使用独立测试库核对迁入和整包恢复后的实时奖励、重复通关及持久化载荷。

2026-12-16，6 项 JVM 单测、3 次 Pixel 7 Pro 模拟器仪器调用、Debug APK、测试 APK 与 Release Manifest 通过。Lint 有 0 项错误、25 条警告。100% 和 150% 字号均核对残局结算及个人中心显示，测试后恢复原字号。实体验收待执行。

证据目录为 `.build/lanzhou-reward-december1/pixel`。
