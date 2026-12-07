# 围棋棋谱拖动定位

拖动棋谱进度条时，回放立即暂停。拖动中的目标由手指控制，棋盘保留已显示的棋谱事件。释放后定位到所选事件，点击「播放」可从该处继续。该操作用于正式归档和 SGF 查看，沿用原有原生规则回放和只读存档边界。

`GoReplayScreenInstrumentedTest#draggingTheTimelineTakesControlFromNativePlaybackUntilExplicitResume` 在横屏查看实际原生棋谱，用触控从播放状态拖到第六手，检查释放前棋盘未定位、释放后落子说明正确，以及重新播放可到终点。100% 与 150% 字号运行时可用 `mocsVisualToken` 采集 `go-replay-scrub-paused.png`。

正式构建、15 项 JVM、Pixel 7 Pro 模拟器 3 次仪器调用通过，覆盖双字号手势和移除复盘页时的暂停规则。已核查 150% 横屏的第六手、进度条和播放按钮，字号已还原。Debug 与测试 APK、Release Manifest、Lint 0 错误（25 条警告）通过。实体设备待验收。
