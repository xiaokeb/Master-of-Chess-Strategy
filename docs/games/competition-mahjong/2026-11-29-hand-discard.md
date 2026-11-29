# 国标麻将点选手牌出牌

轮到本席弃牌时，可点选手牌中由原生规则判定为可出的牌，再按「确认出」提交。再次点击同一张牌可以取消选择。选中时牌有高亮，读屏也能读出选中状态。动作栏仍可用于直接出牌以及摸牌、吃碰杠和报和。

选牌只改变当前页面状态。确认时沿正式赛事原有的校验与存档链提交同一个弃牌指令。局面变更或进入待保存状态时清除选牌。

Pixel 7 Pro 模拟器在普通和 150% 字号通过正式赛事页面专项。当前牌选中和取消均保留原生记录与测试存档。确认后核对原生待认领牌或弃牌区、同一赛事编号和保存字节。两档横屏均核看选牌高亮和确认按钮。53 项 JVM 测试、Debug APK、测试 APK 和 Release 主清单通过。Lint 为 0 错误、25 警告。

随后在同一模拟器以两档字号从首页进入正式赛事，用独立磁盘 Room 验证点选和取消保留原档。注入首次写入失败后，原检查点仍可读取。点击「重试保存」后，用原生 WMO 杠分版本重放并核对实际弃牌。退出并重新进入后，赛事身份和检查点内容一致。Debug APK、测试 APK、Release 主清单及 Lint 通过。此轮实体设备与系统终止进程后的恢复待验收。

[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-hand-discard.1) · [证据清单](../../releases/manifests/v0.1.0-competition-mahjong-hand-discard.1.json)

[生产 Room 验收预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-hand-discard-room.1) · [生产 Room 证据清单](../../releases/manifests/v0.1.0-competition-mahjong-hand-discard-room.1.json)
