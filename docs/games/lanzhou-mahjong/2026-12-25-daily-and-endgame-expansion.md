# 兰州麻将每日残局及新增关卡

残局目录增加每日挑战。同一当地日期首次打开时在已解锁主线关卡中按日选择，成功写入后才打开题目。之后解锁新关、返回目录或重进，当日选择保持不变。日期变更后重新选题；主题筛选仅影响主题随机挑战。每日与主线共用首通记录，打开每日不增加奖励，重复通关仍只计一次。选题保存失败可重试，旧进度完整保留。

两道新题为本项目原创固定牌墙，保留之前三道关卡的编号、解锁顺序和简单篇每关 1 星、10 分。两题都从真实原生回合取得状态并验证合法行动。

| 题目 | 玩法及预期原生结算 |
| --- | --- |
| 4. 续杠补成对 | 已碰四筒，经过一轮摸打后东家摸到第四张四筒。选择续杠，其余三席过牌，由牌墙尾补八筒成对。续杠分为 3、−1、−1、−1；杠上开花后的总净分为 15、−5、−5、−5。 |
| 5. 报听原张打出 | 打掉一筒报听，摸入二筒时仍未胡，只能打出原张，下一轮摸四条自摸。报听后净分为 12、−4、−4、−4。错误弃牌或续杠动作不会增加通关进度。 |

每日选题使用现有独立 Room 记录。LZEP v2 增加日期和关卡 ID，维持 CRC 与冻结前缀校验；无每日选择时原 v1 载荷逐字节保持。选题本身允许空通关前缀，备份仍沿用既有全量容器和棋种记录类型。老 AtomicFile 只接受当时支持的 v1 文件。个人中心只根据已通关前缀汇总奖励。

## 验收

- 独立穷举证实两副牌墙各有 108 张、每种牌四张。第四关唯一可续杠牌是四筒；第五关穷举了起手不同弃牌，只有一筒能形成等待四条的合法报听。题源证明在 `.build/lanzhou-endgame-daily-expansion-private1/prove.py`。
- Kotlin 生产及仪器源码独立编译通过，4 项 JVM 进度测试通过，含原 v1 四份载荷、v2 每日选择、空进度零奖励和新增关兼容。
- 模拟器实盘、双字号截图与整包恢复已通过。设备入口为 `LanzhouMahjongEndgameInstrumentedTest#dailyOpensOutsideThemePersistsBeforePlayAndSharesFirstClear`、`#addedKongAndReadyLockUnlockSuccessivelyThroughTileTouches`、`LanzhouMahjongEndgameRulesInstrumentedTest#nativeAddedKongAndReadyDiscardBranchesHonorOwnershipAndLock`、`LanzhouMahjongEndgameBackupInstrumentedTest#dailySelectionAloneSurvivesWholeBackupAndOldProgressRemainsCompatible`。
- 2026-12-26 以 11cc4308 及八个专属文件集成。27 项 JVM（含 23 项备份测试）、6 次 Pixel 7 Pro 模拟器仪器调用通过，Lint 0 错误、25 警告。已复核 12 张截图，滚动可见整手牌和明杠、报听限制、净分与奖励。第五关累计 5 星 50 分，系统字号已恢复。实体设备待验收。
