# 国标麻将观战牌桌调速

正式自动演局的控制区新增 0.5× 到 4× 连续滑块。拖动期间预览倍率，松手提交一次。既有播放与保存设置仍可使用。牌桌调速沿用现有 Room 检查点，保留当前暂停、续局、归档和后台设置。播放中使用新倍率重排下一步计时，后台最小间隔仍生效。

`CompetitionMahjongAutoPlaybackTest#tableSpeedReplacesTheTimerAndMergesOnlyTheCurrentRunsSpeed` 验证当前演局及时换用新节奏，忽略旧演局和相同倍率请求。`CompetitionMahjongAutoPlayContentTest#tableSpeedPersistsOneChangeWithoutAdvancingPausedNativePlay` 驱动真实原生牌桌和隔离 Room，检查 1.75× 一次提交、动作历史保持一手、重入同一演局后恢复。通过 `mahjong_auto_visual_token` 传入 UUID 可记录 `table-speed.png`。

21 项定向 JVM 和 4 次 Pixel 7 Pro 仪器测试通过。复核了 150% 字号的横、竖屏，包括横屏侧栏的 1.75× 滑块和同一局面。字号和旋转已恢复。Debug 主 APK、测试 APK、Release 主清单构建通过，Lint 为 0 错误、25 警告。实体设备待验收。[证据清单](../../releases/manifests/v0.1.0-competition-mahjong-auto-table-speed.1.json)
