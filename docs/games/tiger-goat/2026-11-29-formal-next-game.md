# 虎羊棋正式对局下一局

正式人机局结束并保存后，终局操作区可直接选择「下一局」。新局使用标准 B 型开局，沿用执方及当前正式人机难度，分配新的对局编号。进行中的「重开」仍要求确认。

新局通过原有活动存档事务保存，既有棋谱和收藏保留。首次写入失败时，留存原有活动存档，可重试同一新局。终局前的「下一局」指令不会改动活动棋局。

17 项正式对局 Owner 单测通过。Pixel 7 Pro 模拟器以普通与 150% 字号从正式终局点击「下一局」，注入首写失败并重试，核对新的对局编号、难度、执方与标准开局字节，以及旧棋谱和收藏仍可回放。已核看两档横屏的终局入口和新局。Debug APK、测试 APK 与 Release 主清单通过，Lint 0 错误、25 警告。实体设备专项待验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-formal-next-game.1) · [证据清单](../../releases/manifests/v0.1.0-tiger-goat-formal-next-game.1.json)
