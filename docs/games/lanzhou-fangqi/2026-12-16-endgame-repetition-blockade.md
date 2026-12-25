# 兰州方棋残局第五关「禁重封三子」

项目自编局面归入「封锁」主题。完成第四关后从正式残局目录进入，也会纳入已开放的随机与每日题池。「禁重封三子」首次通关获得 1 星、10 分，沿用其他简单篇关卡的奖励。

题面从黑先的原始局面保留三步历史。以下坐标以左上角为 (0,0)。黑方 (6,5) → (6,4)，红方 (5,3) → (6,3)，黑方 (6,4) → (6,5)。轮到玩家行棋时，红子返回 (5,3) 将重现黑先的起始局面，原生规则拒绝这一步并保持盘面。红子改走 (6,4) 会堵住三枚黑子的全部出口。

独立规则枚举了 7 个几何可走的红方候选。只有返回原点造成历史重复，只有封住 (6,4) 取得胜利。结算重新核对完整预置历史及后续一回合的原生重放。相同棋盘若缺少预置历史，即使能封锁获胜也无法作为本题通关记录。

学习行上限从 16 增至 17，继续使用既有 Room 表和整包紧凑 v2 格式。旧四关 ID、顺序、首通记录和当日已选题保留。本版用于恢复包含第五关的新记录。

2026-12-25 统筹复验时补入第一次构建遗漏的残局页面文件。完整五份源码通过 53 项 JVM 单测和 3 次 Pixel 7 Pro 模拟器仪器调用。普通及 150% 字号均实际触控第四关解锁、本关禁重、封锁胜利及进度保存。两档字号画面中的专用提示、选中棋子、奖励与通关状态已核查。

Debug APK、测试 APK、Release Manifest 和 Lint 通过，Lint 0 项错误、25 条警告。证据目录为 `.build/fangqi-repetition-december2/pixel`，首次失败日志保留在 `.build/fangqi-repetition-december1`。实体验收待执行。

| 验收 | 方法 |
| --- | --- |
| 原生枚举、禁重拒绝及拒绝缺少历史的结算 | `FangqiEndgameAdmissionInstrumentedTest#nativeHistoryPuzzleRejectsRepetitionAndRequiresTheAuthoredHistoryForAWin` |
| 正式目录解锁、棋盘节点中心触控、原生通关及存档 | `FangqiEndgameInstrumentedTest#productionHistoryPuzzleRejectsRepeatedMoveThenSavesTheBlockade` |
