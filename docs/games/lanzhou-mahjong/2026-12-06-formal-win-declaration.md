# 兰州麻将正式对局的主动胡牌声明

正式人机可以在本机出牌，或本机尚未回应他家弃牌、抢杠时声明胡牌。普通「胡牌」按钮继续显示原生确认可胡的动作。没有普通胡牌动作时，单独的「声明胡牌」入口会提示本盘将按炸胡处理，玩家可取消或确认。取消不写入对局。确认后宿主在当前存档 Owner 下比较确认所见局面并重新校验本机资格，交由原生裁定并提交原有 Room 首结事务。局面变化时需要重新确认。待保存时不能再声明，失败后复用同一结算请求重试。

新局按用户已确认的桌规向三家各付底分 24 倍，旧 `LZMJ` v1 按其原计罚向三家各付 8 倍。已有杠分按原规则保留。正式四席统计记录炸胡，胜场资格不增加。该入口将需求第 2.4.4 节的炸胡判定接到人机牌桌，保留其他不合法操作原有的拒绝和反馈。 [正式需求](../../requirements/项目文档.md) · [新旧计罚规格](../../requirements/lanzhou-mahjong-false-win-v2.md)

正式构建、38 项 JVM、Pixel 7 Pro 模拟器 4 次仪器调用通过。完成 100% 与 150% 字号触控，核验了 150% 字号的确认和四席结算截图。设备字号已还原。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备与横屏专项待验收。

`LanzhouMahjongProductionHostVisualTest#formalWinDeclarationRequiresConfirmationAndRetriesNativeFalseWinSettlement` 验证取消、普通越权和过期局面拒绝、确认、写入失败和重试一次结算，并用 `mocsVisualToken` 采集确认与结算截图。`#explicitDeclarationInResumedLegacyRoundUsesItsOriginalPenalty` 验证旧局计罚。`LanzhouMahjongTableScreenTest#separateWinDeclarationAppearsOnlyAtTheViewersUnansweredWindowWithoutALegalWin` 检查出牌、碰杠响应、抢杠和正常胡牌资格。
