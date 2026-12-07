# 兰州方棋棋谱播放与调速

正式棋谱和自动演局终局复盘共用播放控件。默认 1 倍速，可切换到 0.5、2、4 倍。每一次原生走子或吃子占一帧，当前帧恢复完成后才开始等待下一步。

上一步、下一步和跳至终局会暂停。退出前台、到达终局、当前帧恢复失败时也会暂停。返回前台后需手动继续。记录及正式结算沿用原有存储。

`FangqiRecordPlaybackInstrumentedTest#formalRecordPlaysAtSelectedRateAndPausesUntilResumedExplicitly` 从首页打开真实 Room 棋谱，覆盖慢放、暂停、后台返回、手动跳步、快放终局和存档稳定性。另回归现有棋谱筛选、收藏、复盘和删除后的结算保留。

首轮大字号截图发现棋盘落到控件下方。正式棋谱已改为横屏并排，并增加暂停和终局的棋盘可见性断言。最终候选 17 项 JVM、Pixel 7 Pro 模拟器 3 次仪器调用通过，核查 150% 字号下完整棋盘、状态和速度按钮同时可见。字号已还原。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备待验收。

[页面规划与交互规则](../../requirements/page-interactions.md)
