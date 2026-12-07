# 兰州麻将残局主题与随机挑战

主题「接牌点炮」「七对自摸」「杠上开花」分别对应三道已发布残局。全部主题展示原主线顺序。筛选后保留原关卡编号和锁定状态。返回目录时保留当前主题。

随机挑战从当前主题内已开放的关卡抽取，已通关的关卡也可重玩。当前主题只有锁定关卡时，随机按钮禁用并显示原因。筛选和随机共用正式残局与原生规则，只有通关才写入现有 Room 进度。

`LanzhouMahjongEndgameInstrumentedTest#productionThemesKeepLockedRowsAndRandomUsesOnlyUnlockedMatches` 覆盖首关随机、主题隔离、空池、真实通关解锁、返回保留筛选和原有编号。

2 项 JVM、Pixel 7 Pro 模拟器 3 次仪器调用通过。检查了 100% 和 150% 字号下的触控，以及 150% 下的锁定提示与已开放关卡画面。字号已还原。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备待验收。
