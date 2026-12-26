# 围棋共气解危及连接进阶题

正式残局目录在原 26 题之后加入三道项目自编困难题，各有唯一成功着。三个题面分别考察双组同时解危、提子与补断、共用真眼，沿用正式原生规则及残局成功条件。

| 题目 | 局部条件与唯一成功着（从零计坐标） |
| --- | --- |
| 双组同时解危 `shared-escape` | 13 路，两组黑子各一气，均为 (3,3)。在该点接通后，两组共用 (3,2)、(3,4) 两口气。 |
| 提子补断 `connection-counter-capture` | 9 路，两组黑棋待连接，白子 (3,2) 的最后一气是 (3,3)。在该点连接两组，并立即提掉白子。 |
| 补断成双眼 `repair-separated-eye` | 9 路，(0,1) 由同一黑棋组包围，(0,3) 由两组黑棋共同围住。黑棋走 (1,4) 接通两组，两个空点均成为同组真眼。 |

第一题加入「寻找棋子的气」课程，后两题加入「连成一个棋组」课程，课程关联题共 15 项。残局总数为 29，新增每题首次通关记 1 星、40 积分。原 26 题的编号、首次通关累计 980 分、存档格式与日常选择保留。完成新增三题后的累计奖励为 29 星、1100 分。

逃出打吃的目标支持同时标记多组初始被打吃的黑棋。只有所有目标组均存活并至少拥有两口气时才判定完成，旧单目标条件保持一致。每题的合法非解着均不改变题面。

验收选择器如下。

- `GoEndgameNativeInstrumentedTest#sharedEscapeAndConnectionTacticsReachTheirDistinctRulesGoals` 穷举三个局面全部原生合法落点，检查唯一成功着、打吃解危后的气点、提子以及真眼禁着。
- `GoLessonPracticeNavigationTest#newLibertiesAndConnectionPracticesPersistThreeFirstClearsAndReturnToTheirLessons` 自正式入口尝试未开放关，随旧题前缀解锁三题，实际触控错误着及唯一成功着，核对奖励、课程返回、Room 记录。

独立 Kotlin 编译覆盖生产代码及两个仪器测试源码。38 项定向 JVM 测试通过，包括全部单手题、三道新题唯一解枚举、旧进度字节往返和 29 关各阶段的解锁、每日选题以及课程关联。截图文件为 `go-new-tactic-shared-escape.png`、`go-new-tactic-connection-counter-capture.png`、`go-new-tactic-repair-separated-eye.png`。

2026-12-26 统筹以主线 2deee4d3 和六个围棋文件构建。50 项 JVM、3 次 Pixel 7 Pro 模拟器仪器调用通过，Lint 0 错误、25 警告。逐张核查两档字号共六张通关图，棋盘及奖励可见，大字号滚动后可返回主线。三道题依次首通后累计 29 星、1100 分。已恢复系统字号，实体设备待验收。
