# 兰州麻将结算保护

胡牌、炸胡或黄庄进入终局后，牌桌停用出牌和辅助操作。即使结算前留有悔棋点，正式对局宿主也拒绝撤回。已结算的存档打开后直接显示结算，保留原存档时间与首结回执。点击「下一盘」按结算确定的庄位另开一盘。

33 项宿主 JVM 测试通过，覆盖胡牌与黄庄、终局拒绝悔棋／提示／出牌、重新打开时保留原存档，以及从终局开启下一盘。

Pixel 7 Pro 模拟器在普通和 150% 字号均通过黄庄牌桌专项。待保存时停用「下一盘」，保存后可开启。已核看两档横屏下的黄庄摘要、轮庄信息和按钮。真实 Native／Room 专项核对重新打开牌桌后的首结回执与原存档，以及下一盘庄位。Debug APK、测试 APK 和 Release 主清单通过。Lint 为 0 错误、25 警告。实体设备和杀进程恢复待专项验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-terminal-finality.1) · [证据清单](../../releases/manifests/v0.1.0-lanzhou-mahjong-terminal-finality.1.json)
