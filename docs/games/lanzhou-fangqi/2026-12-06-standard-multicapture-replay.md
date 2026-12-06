# 兰州方棋标准开局的逐子复盘

用例通过生产首页进入兰州方棋自动演局，读取隔离 Room 中的标准开局终盘。棋谱复用项目自编的 50 步红方胜样本，每帧由原生规则恢复。测试拍摄第一次吃子后的棋盘，供 100% 与 150% 字号复核。

| 棋谱步骤 | 页面与棋盘 |
| --- | --- |
| 0 | 红先，第一枚目标黑子在原位，第二枚目标点为空。 |
| 2 | 黑方移子完成，两个目标点都有黑子。 |
| 3 | 红方一步成两方，提示待吃两子，两枚黑子仍在。 |
| 4 | 第一枚目标黑子移除，红方还可吃一子。 |
| 5 | 第二枚目标黑子移除，换黑方行棋。 |

从第 5 步回退后重新出现第 4 步的盘面。直达终局显示第 50 步红胜。从复盘按钮返回后，仍是同一已暂停的终盘且保存字节保持一致。点击继续才创建第 2 局，正式人机存档保持原样，复盘过程不创建收藏。

设备选择器为 `com.masterofchessstrategy.ui.FangqiAiProductionInstrumentedTest#standardAutomaticReplayShowsBothCapturesAndResumesTheSeries`。Pixel 7 Pro 在 100% 和 150% 字号各通过一次，已复核 150% 横屏截图的棋盘、步数、待吃数和复盘按钮。Debug 主 APK、测试 APK 和 Release 主清单构建通过，Lint 为 0 错误、25 警告。此节点仅增加设备回归，已有 JVM 证据沿用。实体设备待验收。

[证据清单](../../releases/manifests/v0.1.0-fangqi-multicapture-replay.1.json)
