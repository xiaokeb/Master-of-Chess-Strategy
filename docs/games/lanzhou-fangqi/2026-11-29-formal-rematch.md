# 兰州方棋正式对局再开一局

正式人机局的首次结算写入后，棋盘上方显示「同难度下一局」。创建沿用正式入口的标准开局和资格校验。写入失败时保留原终局，可用同一创建请求重试。创建成功后关闭旧棋盘并打开新局，落子和提示、悔棋的用量从零开始。原谱和赛果保留。

Pixel 7 Pro 模拟器在普通和 150% 字号均通过生产导航、原生棋盘和 Room 专项。测试包含认输写入失败、续局创建写入失败、重试、旧谱保留和返回入口后的活动局刷新。检查了两档字号下的终局和新局画面。37 项 JVM 单测、Debug APK、测试 APK 和 Release 主清单验证通过。Lint 为 0 错误、25 警告。

本节点的实体设备与应用进程重启专项待验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-fangqi-formal-rematch.1) · [证据清单](../../releases/manifests/v0.1.0-lanzhou-fangqi-formal-rematch.1.json)
