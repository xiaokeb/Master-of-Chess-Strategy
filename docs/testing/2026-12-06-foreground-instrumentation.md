# 定向 Android 测试启动验证

Pixel 7 Pro 从已启用 Android SDK 的命令会话直接启动。旧快照与当前模拟器不兼容，启动已回退到冷启动。ADB 返回 `device`，`sys.boot_completed` 为 `1`。

`test-instrumented-class.ps1` 在当前 PowerShell 会话调用 ADB，并将标准输出和标准错误写入原有独立日志。脚本继续核对目标为模拟器、两份 APK 安装成功、ADB 退出码、JUnit 回执和实际测试数量。测试 APK 更新安装，应用数据保留。需要在仪器运行期间轮询检查点或终止应用进程的专项脚本继续使用原有流程。

| 用例 | Pixel 7 Pro 结果 | 日志目录 |
| --- | --- | --- |
| 兰州麻将缺一门实战的合法弃牌与写入重试 | 实际运行 1 项并通过 | `df13321e3ae849a6b63399753cec27aa` |
| 匹配不到方法时的测试数量校验 | Android 返回 `OK (0 tests)`，脚本拒绝 | `ddf23ecb04184dbba90a77c919cc4adc` |

两次运行使用 `v0.1.0-lanzhou-native-lesson-drills.1` 验收时的主 APK 与测试 APK。日志在构建目录的 `.build/instrumented-class/` 下。实体设备待连接。
