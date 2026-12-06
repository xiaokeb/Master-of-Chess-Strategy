# 兰州麻将报听实战

第六课新增一局固定牌墙教学，沿用需求中的报听规则。打出一筒可报听。下一轮摸到二筒，原生规则只允许原张打出。继续摸到五万后可自摸。底分为一分，报听翻倍后其余三家各付四分，四席净分为 `12, -4, -4, -4`。

试打不能听牌的起手牌，或在报听后尝试换掉旧牌，都会保持原手牌并提示纠正。确认原生胡牌后才写入第六课进度。练习局不计正式战绩。课程编号、问答路径和备份格式保持兼容。

设备验收入口为 `LanzhouMahjongLearningProductionInstrumentedTest#readyDrillRejectsHandChangesAndScoresNativeReadySelfDraw`。用隔离 Room 检查两种非法选择、两轮真实摸打、自摸结算和进度写入。首轮用例把五万的张数写少了一张，修正后核对摸打前后的完整手牌。普通字号的三项成功回执保留，ADB 恢复后仅补 150% 字号的报听实战。

31 项 JVM 和 Pixel 7 Pro 共 4 次设备测试通过。主 APK、测试 APK 与 Release 主清单构建成功，Lint 为 0 错误、25 警告。已查看 150% 字号的结算截图，确认四席分数可读，设备字号已恢复。实体设备待验收。[证据清单](../../releases/manifests/v0.1.0-lanzhou-ready-drill.1.json)
