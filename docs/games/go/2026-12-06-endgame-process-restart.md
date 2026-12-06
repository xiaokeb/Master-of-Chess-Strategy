# 围棋残局实际进程重启验收

专项使用 Debug 包内的封闭测试宿主，走正式首页、围棋模式与残局页面。宿主按本次 UUID 建立独立 Room 文件。前一阶段在「三门收紧」实际落下两手，等待白方应手及检查点提交。脚本确认检查点中的进程与 ADB 看到的应用进程一致后，只终止该进程。保留第一次仪器运行的中断日志。

后续阶段重新启动仪器测试，要求进程号不同，打开同一份 Room 文件，从正式入口恢复到只余一手的局面，走完后核对通关、积分和检查点清除。验收结束后只删除本次 UUID 创建的临时进度及证明文件。

运行入口为 `tools/android/go/test-endgame-process-restart.ps1`。先更新安装同一源码构建的 Debug 主包和测试包，显式传入 ADB 路径、模拟器序列号和输出目录。两阶段结果分别写入 `interrupted-instrumentation.log`、`restored-instrumentation.log`，被终止进程号写入 `identity.txt`。

Pixel 7 Pro 模拟器确认进程 13337 在存档提交后终止。中断日志报告 `Process crashed.`，新进程的恢复断言通过 1 项。Debug 应用、测试 APK 和 Release Manifest 构建通过，Lint 为 0 错误、25 警告。实体设备待验收。
