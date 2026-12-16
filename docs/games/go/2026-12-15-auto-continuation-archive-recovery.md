# 围棋自动续局归档恢复

专项覆盖自动系列第 2 局确认终局后、保存第 3 局前的两种持久状态。两者都用原生引擎执行双虚和双方确认，并由正式 Room 仓库建立首份归档。一种仅保留原始归档，另一种已经写入公开棋谱及其投影。

先由专用围棋 QA 进程读取并确认第 2 局持久状态，记录第一份归档的身份和时间，再按已核对的 PID 终止该进程。正式页面冷启动后应打开暂停的第 3／3 局，保留原两手开局并补齐唯一公开棋谱和投影。再次终止专用进程，核对恢复出的新局 ID、开局和活动检查点散列、首份归档时间及其公开记录均一致。自动系列的排位结算数应为零。

使用同源主 APK 和测试 APK。驱动 `tools/android/go/test-auto-continuation-process-restart.ps1` 接受 `-Adb`、`-Device` 和新 `-OutputDirectory`，通过 `GoFormalProcessCheckpointInstrumentedTest#seed` 建立两套 UUID 独立档案。输出两套种子测试日志、各三份进程收据及恢复后截图，供模拟器验收核查。 [较早恢复场景](2026-11-10-formal-process-recovery.md)

2026-12-16，两种边界在 Pixel 7 Pro 模拟器的 100% 和 150% 字号各验证一次。4 次种子仪器调用、8 次待验收状态的实际进程终止、47 项 JVM 单测通过。四组都恢复到原开局的第 3 局且暂停，只保留一条原终局归档和公开棋谱。双字号截图核对棋盘、暂停状态和继续按钮。

Debug APK、测试 APK、Release Manifest 和 Lint 通过。Lint 有 0 项错误、25 条警告。证据目录为 `.build/go-archive-recovery-december1/pixel`。实体验收及不同棋盘尺寸的同类恢复待测。
