# 兰州麻将残局第三关 · 明杠补牌

南家打出四筒，东家持三张四筒。碰与过均是合法动作，但这两条路线不会补牌，挑战可以重来。明杠从牌墙尾补八筒，先按底分一分结算明杠，四席净分为 `3, -1, -1, -1`。东家再声明自摸，原生规则识别杠上开花，最终四席净分为 `15, -5, -5, -5`。题面使用自编固定牌墙。界面显示公开弃牌、东家的明杠和实际补牌，其他三席只显示暗牌张数。

第三关在原有 `discard-win,seven-pairs` 后追加 `exposed-kong`。前两关完成后开放。合法碰牌、过牌和明杠后的进行中状态均不记录通关，正式四席战绩与教程继续独立。原有 `LZEP` v1、Room 表和整包备份类别沿用，已发布的两关字节前缀保留。

| 验收项 | 设备用例 |
| --- | --- |
| 正式入口、碰牌失败、补牌展示、原生结算和通关写入 | `LanzhouMahjongEndgameInstrumentedTest#productionExposedKongShowsTailTileAndRecordsOnlyCompletedWin` |
| 两条合法失败路线、尾部补牌、四席分账、原生暗牌隔离 | `LanzhouMahjongEndgameRulesInstrumentedTest#nativeKongKeepsSupplementAndPaymentsDistinctFromLegalPungOrPass` |
| 已发布两关 v5 备份解锁第三关和三关备份往返 | `LanzhouMahjongEndgameBackupInstrumentedTest#publishedTwoPuzzleBackupUnlocksTheThirdAndExpandedProgressRoundTrips` |

33 项 JVM 测试、5 次 Pixel 7 Pro 模拟器测试通过，包含 100% 与 150% 字号正式入口、既有关卡回归和备份往返。人工复核大字号补牌与结算画面。Debug 应用、测试 APK 和 Release 主清单构建通过。Lint 0 错误、25 警告。实体设备待验收。
