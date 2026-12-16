# 围棋提子课程进阶练习

「提走最后一口气」新增两项正式棋盘练习。十三路「角上曲三子」要求把三颗相连的白棋视为一组，找出整组的最后一口气。九路「沿边四手追提」要求根据白棋的应手继续封堵，最多四手提走目标。两个题面均来自已发布的自编围棋残局。

课程入口沿用残局主线的解锁顺序。锁定时显示目标题和前置关；完成后沿用同一份首次通关进度与奖励，可返回原知识点。残局通关不会增加课程完成数或正式战绩。

课程配对 JVM 单测 5 项、Pixel 7 Pro 模拟器仪器调用 3 次通过。设备专项覆盖全部 12 个关联题的原生解法，以及新增两题的 Room 解锁、实际落子、保存和返回。用例为 `GoLessonPracticeNavigationTest#allLinkedExercisesUseTheActualProductionRulesAndReachTheirGoals` 和 `GoLessonPracticeNavigationTest#captureLessonTeachesBentChainAndFourMoveChaseWithoutBypassingMainline`。

100% 和 150% 字号均核看棋盘、通关状态和返回课程入口。Debug APK、测试 APK、Release Manifest 和 Lint 通过。Lint 有 0 项错误、25 条警告。证据目录为 `.build/go-capture-lesson1/pixel`，实体验收待执行。
