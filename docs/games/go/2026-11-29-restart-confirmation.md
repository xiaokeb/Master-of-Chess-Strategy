# 围棋重开确认保留行棋

打开「重新开始」确认框时，棋盘保留当前 AI 播放状态。选择「保留本局」后，已启用的 AI 仍会应答，玩家主动暂停的 AI 保持暂停。确认重开时才通过现有对局事务停止旧搜索并创建独立新局。活动局切换时旧确认框关闭。

Pixel 7 Pro 模拟器在普通和 150% 字号运行同一专项，验证取消后原棋谱字节和对局编号保持、继续落子有 AI 应答、主动暂停保留，以及确认后标准开局和辅助用量归零。首轮使用生产对局 Route、原生围棋规则、文件存档和确定性测试策略。22 项定向 JVM 测试、Debug APK、测试 APK 和 Release 主清单通过。Lint 为 0 错误、25 警告。

随后以两档字号从正式入口创建并恢复同一盘 9 路人机对局。取消重开后，编号与棋谱字节保持。继续落子后由真实 KataGo 应答，生产 Room 同局累计四着，轮回黑方。核对原生回放和两档横屏截图。实体设备回归待验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-restart-confirmation.1) · [证据清单](../../releases/manifests/v0.1.0-go-restart-confirmation.1.json)

[KataGo 验收预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-restart-confirmation-katago.1) · [KataGo 证据清单](../../releases/manifests/v0.1.0-go-restart-confirmation-katago.1.json)
