# 虎羊棋简单人机提示

正式简单人机在玩家行棋时提供「提示」。原生搜索基于当前版本的棋局给出合法建议。界面用文字说明移羊、摆羊、走棋、跳吃、结束连跳或停着，并在涉及棋盘落点时用圆圈标记。玩家可以按提示操作，也可自行选择。提示出现前后，Room 活动棋局记录和行棋历史应一致。

提示等待期间仍可行棋。接受动作、悔棋、重开或退役后，旧建议失效。搜索失败可重试，行棋入口保持可用。建议只保留在当前页面会话中。支持现有简单档不限次数的口径。

## 验证范围

- `TigerGoatFormalGameOwnerTest` 检查仅玩家回合可请求、建议不执行或保存、按提示走棋后清除及无效建议不阻断下一回合。
- 生产仪器方法 `TigerGoatNavigationIntegrationTest#formalHintHighlightsALegalOpeningRemovalWithoutChangingTheCheckpoint` 从正式入口进入执虎对局，检查真实提示点、Room 行情前后一致、按建议移羊后合法 AI 摆羊，最后用原生规则复演并核对 MOCT 字节。图像 `formal-opening-hint.png` 用于核对圈注、题面与横屏。
- 集成构建、模拟器与实体设备结果由统筹记录。

Pixel 7 Pro 模拟器以标准与 150% 字号从正式入口验证羊点提示，Room 原记录保持一致。玩家按提示操作后，AI 摆羊及其棋谱通过原生复演。Debug 双 APK、Release 主清单和 Lint 通过。Lint 0 错误、25 警告。运行 14 项 JVM 单测。实体设备待验收。
