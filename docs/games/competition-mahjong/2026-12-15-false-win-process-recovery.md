# 国标麻将错和后的进程恢复

专项从采用新版 WMO 杠计分的正式中等难度赛事开始。测试用 UUID 独占数据库，经正式赛事牌桌确认主动报和。原生重建后的公开快照须显示实际扣分、其余三家各得相同分数，以及本席停和。积分累计表仍按已结算盘数计，当前盘罚分单独保留。[国标麻将规则规格](../../requirements/competition-mahjong-rules.md)

| 阶段 | 核验 |
| --- | --- |
| 确认错和 | 正式牌桌显示停和，原生公开快照仅禁本席和牌。错和前后的存档摘要发生变化。 |
| 重启专用进程 | 进程 PID 改变，赛事号、盘号、四席罚分、停和标志、原生存档与 Room 快照摘要一致。 |
| 继续出牌 | 停和后仍可合法点选手牌并确认出牌。原生本席弃牌多出指定的一张。 |

测试使用 `CompetitionMahjongFormalProcessInstrumentedTest#seedWmoKongsMediumFalseWinTable` 准备独占数据库。前后两次均运行 `CompetitionMahjongFalseWinRecoveryInstrumentedTest#verifyFalseWinOnEitherSideOfProcessDeath`，第二次传入 `mahjong_process_reopen=true`。主机脚本会核对收据与专属进程 PID、终止进程并收集 `initial`、`penalty`、`restored`、`continued` 画面和收据。

安装同一候选的 Debug APK 和测试 APK 后，从 PowerShell 7 调用 `tools/android/competition-mahjong/test-false-win-recovery.ps1`，传入 `-Adb`、`-Device` 和当次独立的 `-OutputDirectory`。测试在罚分提交后等待主机终止专用进程。主机通过 adb shell 读取外部测试标记，通过应用 UID 核对私有收据及终止已确认的专用 PID。

2026-12-15 在 Pixel 7 Pro 模拟器的 100% 和 150% 字号各通过准备、错和及恢复三项仪器调用。两轮均为本席 −60 分、其他三席各 +20 分。冷启动后保留相同赛事、盘号和停和状态，并从原手牌继续合法出牌。抽查了罚分和恢复截图，测试结束恢复了原字号。

27 项 JVM 单测、Debug APK、测试 APK、Release Manifest 和 Lint 通过。Lint 有 25 条警告、0 项错误。实体验收和其他难度的跨进程错和组合待测。证据目录为 `.build/competition-false-win-process-december3/pixel`。
