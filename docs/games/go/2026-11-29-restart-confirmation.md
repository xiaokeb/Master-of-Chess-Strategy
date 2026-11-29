# 围棋重开确认保留行棋

打开「重新开始」确认框时，棋盘保留当前 AI 播放状态。选择「保留本局」后，已启用的 AI 仍会应答，玩家主动暂停的 AI 保持暂停。确认重开时才通过现有对局事务停止旧搜索并创建独立新局。活动局切换时旧确认框关闭。

Pixel 7 Pro 模拟器在普通和 150% 字号运行同一专项，验证取消后原棋谱字节和对局编号保持、继续落子有 AI 应答、主动暂停保留，以及确认后标准开局和辅助用量归零。界面使用生产对局 Route、原生围棋规则与文件存档，AI 应答由确定性测试策略驱动。两档字号取消后的棋盘和控件已人工核对。22 项定向 JVM 测试、Debug APK、测试 APK 和 Release 主清单通过。Lint 为 0 错误、25 警告。此改动的 KataGo 真机回归待验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-restart-confirmation.1) · [证据清单](../../releases/manifests/v0.1.0-go-restart-confirmation.1.json)
