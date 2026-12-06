# 兰州麻将残局牌面交互

残局复用正式牌桌的牌面。东家每张手牌均单独显示，能够分别选中同牌。轮到出牌时，选中牌后在手牌区确认打出。响应南家弃牌时，单独显示公开牌面和当前行动。东家摸牌后，手牌可以查看，当前步骤只提供自摸操作。其余三席仅显示暗牌张数。

`LanzhouMahjongEndgameInstrumentedTest#productionMainlineRetainsTwoNativeWinsWithoutChangingLessonsOrMatches` 验证真实触控、选中语义、显式确认、公开弃牌、暗牌隔离、结算和通关重入。`LanzhouMahjongEndgameRulesInstrumentedTest` 核对两题胜法和原生视图的暗牌隔离。

31 项 JVM 测试、4 次 Pixel 7 Pro 模拟器测试通过，包含 100% 和 150% 字号的正式入口及常规牌桌出牌回归。已复核大字号下公开弃牌、同牌选中和确认打出。Debug 应用、测试 APK 及 Release Manifest 构建通过，Lint 0 错误、25 警告。实体设备待验收。
