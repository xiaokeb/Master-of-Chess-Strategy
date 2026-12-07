# 国标麻将正式赛事逐盘复盘

在「赛事历史」打开一份已结算的成绩单。保留可验证逐盘档案的赛事可选择「回看本盘」。旧成绩单仍可查看排名与各盘结算，并提示逐盘回放的可用情况。

复盘使用该场赛事已记录的种子、原座位、规则版本、AI 策略及本机玩家动作，单独重建所选一盘。终局须与成绩单同盘结果一致，核对和牌或荒牌、四家分数、和牌者、点炮者和番数。只有校验通过才提供固定本席的公开画面。其他席暗手和牌墙仍由原生会话隔离，使用正式牌桌已有的终局公开信息。

可手动前后步进、跳到终局，或以 0.5×、1×、2×、4× 播放。每个原生动作对应一步。手动跳步和切离前台会暂停，终局停止。复盘按需读取档案，保留原成绩单和当前赛事进度。

- `CompetitionMahjongNavigationIntegrationTest#completedFormalSeriesReplaysSelectedHandInReadOnlySeatView` 从正式入口打开实际存储的十六盘档案，选第 16 盘、往返步进、选择速度、播放和查看终局，比较操作前后的正式档案字节。支持用 `mocsVisualToken` 采集 `formal-replay-opening.png` 和 `formal-replay-terminal.png`。
- `CompetitionMahjongNavigationIntegrationTest#completedSeriesHistoryCanBeViewedFavoritedAndDeletedThroughProductionNavigation` 覆盖老成绩单的回放提示、查看、收藏与删除。
- `CompetitionMahjongPrivateSeriesReplayInstrumentedTest#wmoSeriesRestoresAndRegeneratesSixteenJournalsUnderItsOwnScoring` 验证本席随盘号轮换、逐帧对手暗手隔离、终局一致和错误分数拒绝。

正式构建、21 项 JVM、Pixel 7 Pro 模拟器 4 次仪器调用通过。150% 横屏图核查了第 16 盘的本机北座、未公开对家的手牌数量、逐步与调速控制，以及第 222 步公开终局。速度栏和结算区可分别滚动。字号已还原。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备待验收。 [逐盘证据](2026-11-09-private-series-replay.md) · [棋谱交互规格](../../requirements/page-interactions.md)
