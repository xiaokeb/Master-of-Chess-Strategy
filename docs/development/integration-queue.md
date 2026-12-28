# 跨棋种集成与统一提交队列

## 2026-12-28 合并与验收

- 国标麻将[步步高训练](../games/competition-mahjong/2026-12-28-shift.md) `6e4b53b5` 与[结算手牌显示](../games/competition-mahjong/2026-12-28-hand.md) `498e0f81` 已发布。主线共 54 题。两个节点各通过 17 项单测和 7 次模拟器测试，实体设备待验收。
- 兰州麻将第十一关[七对接炮](../games/lanzhou-mahjong/2026-12-28-pairs-claim.md) `4fcb6ea8`、[响应按钮](../games/lanzhou-mahjong/2026-12-28-response.md) `1e3d745a` 与[手牌显示](../games/lanzhou-mahjong/2026-12-28-header.md) `5cb92712` 已发布。两档字号均能直接响应来牌。
- 虎羊棋第十三关「逼虎入右角」合入 `fc123d00`。11 项 JVM、15 次模拟器测试和 4 张截图通过。[验收](../games/tiger-goat/2026-12-28-right-corner.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-right-corner.1)
- 围棋第 70 局已核对全部 39 种首应，现有深度下仍未证明。累计正式复算保持 34/140。[反攻诊断](../games/go/2026-12-28-slot-70.md)

## 2026-12-27 合并与验收

- 兰州麻将第十关「报听接炮」已合入 `c6b0d12d`。7 项 JVM、18 次模拟器测试通过，核对两档字号共 4 张截图和整包备份恢复。[验收](../games/lanzhou-mahjong/2026-12-27-ready-claim.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-ready-claim.1)

- 国标麻将小三元、大三元、小四喜已合入 `0df8204d`，累计 51 题。16 项 JVM、7 次模拟器测试通过，核对 26 种弃牌与 18 张截图。实体设备未复测。[验收](../games/competition-mahjong/2026-12-27-honors.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-honors.1)

- 围棋第二批核查 9 局，槽位 111 复算为白胜 ¼ 子。累计 34/140 局，106 局待审。已核对 `b92778d8` 的审校器源码及 10 份证据。[核验](../games/go/2026-12-27-joint-review-2.md) · [预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-joint-review.2)

- 虎羊棋「截住左路」已合入 `1ff9952b`，累计 12 关。11 项 JVM、14 次模拟器仪器测试及 4 张画面通过。移羊阶段验证 37 个首步和唯一胜线。[验收](../games/tiger-goat/2026-12-27-left-escape.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-left-escape.1)

- 兰州麻将报听七对已合入 `4dcb23ae`，累计 9 关。6 项 JVM、16 次模拟器仪器测试和 4 张画面通过。8 种弃牌中仅打一筒听九条成立。[验收](../games/lanzhou-mahjong/2026-12-27-ready-pairs.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-ready-pairs.1)

- 兰州方棋禁重封角已合入 `0ae62d45`，累计 12 关。55 项 JVM、12 次模拟器仪器测试和 4 张画面通过。原生穷举 7 个首着与 12 条黑方应手，去掉历史后黑方可回角。[验收](../games/lanzhou-fangqi/2026-12-27-corner-review.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-history-corner.1)

- 围棋 18 局复核记录已合入 `4f0b2d27`。第 2、54、78 局通过正式复算，累计 33 局，余 107 局、954 个棋块。未判定四档棋力。[验收](../games/go/2026-12-27-joint-review.md) · [验证预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-joint-review.1)

- 国标麻将全带五、大于五、小于五已合入 `a64a483c`，累计 48 题。15 项 JVM、7 次模拟器仪器测试和 18 张画面通过，32 种弃牌均经原生重放，旧 45 题存档校验通过。[验收](../games/competition-mahjong/2026-12-27-fives.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-fives.1)

- 兰州麻将抢杠胡与报听后抢杠已合入 `00819e82`，累计 8 关。5 项 JVM、15 次模拟器仪器调用和 8 张画面通过。报听后须确认抢杠胡才计首通，普通及报听净得分别为 3 分和 6 分。实体设备待验。[验收](../games/lanzhou-mahjong/2026-12-26-rob-kong.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-rob-kong.1)

## 2026-12-26 后续节点

- 兰州方棋拆方与重组已合入 `e3855105`，累计 11 关。55 项 JVM、11 次模拟器仪器测试及 12 张截图通过。原生核验 28 个首着，真实红胜但未逼出唯一黑步的记录不能通过新题。[验收](../games/lanzhou-fangqi/2026-12-26-rebuild-square.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-rebuild-square.1)

- 虎羊棋两次摆羊已合入 `8e60f881`，累计 11 关。11 项 JVM、13 次模拟器仪器测试和 12 张截图通过。第 9 至 11 关逐一验证 58 个首摆、唯一虎步和唯一收尾。[验收](../games/tiger-goat/2026-12-26-forced-tiger-step.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-forced-step.1)

- 国标麻将全大、全中、全小已合入 `add69e06`，累计 45 题。14 项 JVM、7 次模拟器仪器测试和 18 张截图通过。每题分别验证 7 种弃牌和唯一解。[验收](../games/competition-mahjong/2026-12-26-rank-sets.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-rank-sets.1)

- 兰州麻将暗杠补张已合入 `a2c3b5f5`，累计 6 关。16 项 JVM、13 次模拟器仪器测试和 6 张截图通过。已验证整包恢复后重玩、正式仓储第十课重试和冲突处理。[验收](../games/lanzhou-mahjong/2026-12-26-concealed-kong.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-concealed-kong.1)

- 虎羊棋第 6 至 8 关已合入 `c8556d05`，覆盖待摆阶段两种封锁和移羊阶段山口斜移。11 项 JVM、12 次模拟器调用和 12 张截图通过，三题共复核 83 个合法选择。[验收](../games/tiger-goat/2026-12-26-goat-blockades.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-reserve-blockades.1)

- 兰州方棋组合封锁三题已合入 `a858d38b`，累计 8 关。54 项 JVM、10 次模拟器仪器调用及 12 张截图通过。150% 字号下第 6 关需滚动查看完整返回按钮。[验收](../games/lanzhou-fangqi/2026-12-26-combined-blockades.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-combined-blockades.1)
- 围棋联合活棋审校工具已合入 `203afa31`。沿用每种首攻 60,000 个候选上限，补齐第 0 局双方各 43 种首攻，模拟器复算黑胜。累计正式复算 30 局，余 110 局、967 个棋块。另有 2 局中断和 2 局缺配对。实体设备和四档棋力仍待验收。[验收](../games/go/2026-12-26-sibling-reply-review.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-sibling-reply-review.1)

## 2026-12-25 合并与验收

- 方棋第五关「禁重封三子」已发布，保留三步原生历史并验证重复着法及唯一封锁胜法。提交 `00ace796`，53 项 JVM 和 3 次模拟器仪器调用及双字号视觉通过。 [验收](../games/lanzhou-fangqi/2026-12-16-endgame-repetition-blockade.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-endgame-repetition-blockade.1)
- 象棋新增 12 道两步题，累计 63 关。提交 `2deee4d3`，44 项 Python、13 项 JVM、6 次模拟器仪器调用通过，已核验 12 个源文件和 58 份证据。 [验收](../games/xiangqi/2026-12-25-two-move-variety.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-xiangqi-two-move-variety.1)
- 围棋共气解危与连接进阶三题已发布，累计 29 关。提交 `18bf7740`，50 项 JVM、3 次模拟器仪器调用及两档字号的六张截图核查通过。 [验收](../games/go/2026-12-25-shared-escape-and-connection-tactics.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-shared-escape-connection-tactics.1)
- 国标麻将新增三道特殊牌型实战弃牌，累计 42 题。提交 `11cc4308`，13 项 JVM、7 次模拟器仪器调用通过。18 张截图核对了错误反馈、摸牌、自摸和四席净分。 [验收](../games/competition-mahjong/2026-12-25-special-pattern-discard-batch.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-special-pattern-discard-batch.1)
- 兰州麻将每日残局与两道新题已发布，累计 5 关。提交 `b511a849`，27 项 JVM、6 次模拟器仪器调用和 12 张截图核查通过，整包备份覆盖无通关记录时的每日选题。 [验收](../games/lanzhou-mahjong/2026-12-25-daily-and-endgame-expansion.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-daily-endgame-expansion.1)
- 本批验收跨 12 月 25 日至 26 日。Pixel 7 Pro 模拟器已完成上述验收，ADB 未发现实体设备。

## 2026-12-16 合并与验收

- 象棋的困难与大师篇各增加两道三手残局，正式题库共 51 关。提交 `83d02710`。30 项 Python、13 项 JVM 和 4 次模拟器仪器调用通过。双字号实盘通过触控、Pikafish 应手和成绩保存检查。 [验收](../games/xiangqi/2026-12-15-three-move-endgames.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-xiangqi-three-move-endgames.1)
- 国标麻将正式中等赛事的错和罚分、停和与后续合法出牌通过实际进程终止后的恢复验证。提交 `e5816743`。27 项 JVM 和 6 次模拟器仪器调用通过，图像覆盖 100% 和 150% 字号。 [验收](../games/competition-mahjong/2026-12-15-false-win-process-recovery.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-false-win-recovery.1)
- 兰州麻将残局首通奖励已接入首页及个人中心，主题、随机和主线共享奖励。提交 `90af0d60`。6 项 JVM 和 3 次模拟器仪器调用通过，覆盖失败重试、跨入口去重、整包恢复及双字号界面。 [验收](../games/lanzhou-mahjong/2026-12-15-endgame-first-clear-rewards.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-endgame-first-clear-rewards.1)
- 围棋自动续局归档恢复覆盖公开棋谱生成前后两种中断边界。提交 `d7d7bb0a`。47 项 JVM、4 次模拟器仪器准备、8 次实际进程终止通过，双字号均保持原开局及唯一历史棋谱。 [验收](../games/go/2026-12-15-auto-continuation-archive-recovery.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-auto-continuation-archive-recovery.1)
- 虎羊棋残局首通奖励已接入个人中心，沿用主线、随机和每日共用的进度。提交 `34821532`。10 项 JVM 和 3 次模拟器仪器调用通过，覆盖两档字号、旧档和整包恢复。 [验收](../games/tiger-goat/endgame-growth.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-endgame-first-clear-rewards.1)
- 虎羊棋发布中等篇「三跳破围」和「四跳扫线」，正式残局增至五关。提交 `5093e42e`。8 项 JVM 和 5 次模拟器仪器调用通过，覆盖原生唯一胜线、旧档、正式目录触控和双字号。 [题源与验收](../games/tiger-goat/endgame-intermediate-seeds.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-intermediate-endgames.1)
- 围棋提子课程联动「角上曲三子」和「沿边四手追提」。提交 `3a5789f4`。5 项 JVM 和 3 次模拟器仪器调用通过，核对双字号实盘、解锁、Room 通关记录和返回课程。 [验收](../games/go/2026-12-16-capture-lesson-practice.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-capture-lesson-practice.1)
- 国标麻将增加第 39 题「多人报和按座次裁定」。提交 `91aa44d8`。13 项 JVM、3 次模拟器仪器调用通过，核对过牌或报和两种原生结算、四席净分、奖励保存及双字号。 [验收](../games/competition-mahjong/2026-12-16-closest-winning-seat.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-closest-winning-seat.1)
- 兰州麻将第七课加入点炮实战，只由点炮者付款并保存课程掌握。提交 `7a9c05c4`。31 项 JVM、4 次模拟器仪器调用通过，覆盖双字号、报听自摸和暗杠回归。 [验收](../games/lanzhou-mahjong/2026-12-16-discard-win-lesson.md) · [源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-mahjong-discard-win-lesson.1)
- 围棋、国标麻将、兰州麻将和虎羊棋分别使用 `codex/dev/go`、`codex/dev/competition-mahjong`、`codex/dev/lanzhou-mahjong` 和 `codex/dev/tiger-goat` 记录本地已集成基点。专属源码可并行开发，统筹按实际依赖依次锁定源文件、检查构建及设备、合并主线并推送已验收切片。
- 兰州方棋独立分支 `codex/dev/lanzhou-fangqi` 从已验收的棋谱调速节点继续开发，当前在制项为带真实行棋历史的禁重练习。
- 当前设备证据来自 Pixel 7 Pro 模拟器，实体设备、棋力和内容规模分别继续跟踪。

## 2026-12-07 合并与验收

- 兰州麻将主题筛选与随机残局已在 `6044705c` 发布，分支 `codex/lanzhou-endgame-themes`。2 项 JVM、3 次 Pixel 7 Pro 仪器调用通过，覆盖双字号触控和锁定状态画面。 [验收](../games/lanzhou-mahjong/2026-12-06-endgame-themes.md) · [v0.1.0-lanzhou-endgame-themes.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-endgame-themes.1)
- 兰州方棋残局首通奖励已在 `843a987b` 发布，分支 `codex/fangqi-endgame-first-clear-rewards`。57 项 JVM、4 次 Pixel 7 Pro 仪器调用通过，覆盖跨入口防重复、失败重试、整包恢复及首页、个人中心显示。 [验收](../games/lanzhou-fangqi/2026-12-06-endgame-first-clear-rewards.md) · [v0.1.0-fangqi-endgame-first-clear-rewards.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-endgame-first-clear-rewards.1)
- 兰州麻将主动胡牌声明已在 `f98c3c43` 发布，分支 `codex/lanzhou-formal-win-declaration`。38 项 JVM、4 次 Pixel 7 Pro 仪器调用通过，覆盖新局炸胡各赔 24 倍、旧局各赔 8 倍、二次确认和结算失败重试。 [验收](../games/lanzhou-mahjong/2026-12-06-formal-win-declaration.md) · [v0.1.0-lanzhou-formal-win-declaration.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-formal-win-declaration.1)
- 虎羊棋棋谱调速已在 `32827b87` 发布，分支 `codex/tiger-goat-record-playback`。15 项 JVM、3 次 Pixel 7 Pro 仪器调用通过，覆盖原生连跳、手动暂停、前后台切换和终局。 [验收](../games/tiger-goat/2026-12-06-record-playback.md) · [v0.1.0-tiger-goat-record-playback.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-record-playback.1)
- 方棋棋谱调速已在 `67016524` 发布，分支 `codex/fangqi-record-playback`。首轮大字号检查发现棋盘落到控件下方，改为横屏并排并补可见性断言。最终 17 项 JVM、3 次 Pixel 7 Pro 仪器调用通过。 [验收](../games/lanzhou-fangqi/2026-12-07-record-playback.md) · [v0.1.0-fangqi-record-playback.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-fangqi-record-playback.1)
- 围棋棋谱拖动定位已在 `b265f110` 发布，分支 `codex/go-replay-timeline`。15 项 JVM、3 次 Pixel 7 Pro 仪器调用通过，覆盖手势暂停、松手定位、继续播放和离开页面。 [验收](../games/go/2026-12-07-replay-timeline.md) · [v0.1.0-go-replay-timeline.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-go-replay-timeline.1)
- 国标麻将正式赛事逐盘复盘已在 `915d2485` 发布，分支 `codex/competition-mahjong-formal-hand-replay`。21 项 JVM、4 次 Pixel 7 Pro 仪器调用通过，覆盖原座位、逐步和调速、暗牌隔离、终局一致性及旧成绩单。 [验收](../games/competition-mahjong/2026-12-07-formal-hand-replay.md) · [v0.1.0-competition-mahjong-formal-hand-replay.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-hand-replay.1)
- 象棋自然限着跨进程恢复已在 `ced074e0` 发布，分支 `codex/xiangqi-natural-limit-process-restart`。15 项 JVM 和最终设备用例通过。三个独立进程恢复了同一 120 半回合棋局，申请判和后保留唯一棋谱。 [验收](../games/xiangqi/2026-12-07-natural-limit-process-restart.md) · [v0.1.0-xiangqi-natural-limit-process-restart.1](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-xiangqi-natural-limit-process-restart.1)
- 当前设备证据来自 Pixel 7 Pro 模拟器。实体设备、真实棋力评估及六棋种完整内容验收继续跟踪。

2026-11-09 国标整场赛事与旧档保留：485e7a40f3e8dc8f5ee565d5b5c45813c81ecd47／tag v0.1.0-competition-mahjong-formal-series.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-series.1) id439096226。真实Native与生产Room走完十六盘，第八盘重开磁盘，末盘撤回与重结算、备份恢复后收藏和删除均通过。旧档明确确认后可保留并新开。28项JVM、25个设备方法28次调用，核看两档字号相关10张原图。下一步实现逐盘私有证据并接入可信胜场，继续完整横屏与音画、杀进程和实体设备验收。

2026-11-08 国标正式赛事入口：87358bedb912150dda12861469a867240a8983bf／tag v0.1.0-competition-mahjong-formal-play.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-play.1) id438148095。首页四席、赛事大厅、真实出牌保存与续赛、同库统计和历史已接。110 JVM、38个设备方法40次调用、22张不同原图已检查。双ABI/APK/Manifest通过，Lint 0错误24警告；1999文件干净导出，38路径显式提交。下一步做完整十六盘设备验收、末盘撤回与非空历史，补缺少辅助历史旧档的明确保留入口，再接逐盘证据与可信胜场。高难度、完整横屏与音画、杀进程和实体设备仍待。

2026-11-08 国标正式赛事备份：38aadf62f195f11b0a7497f54a8bfc87a6a84fb3／tag v0.1.0-competition-mahjong-formal-backup.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-backup.1) id438131941。四席正式备份已接生产，旧源保留、候选权限隔离、清表前保护及第四席失败原子回滚已验。125 JVM、52设备方法各执行一次、6张原图中4个不同画面已检查，双ABI/APK/Manifest通过，Lint 0错误24警告。1971文件干净导出、20路径显式提交，源码预发布无APK。下一节点为首次打开、旧档确认迁移、固定Owner及赛事/统计/历史路由。完整横屏、可信胜场、强度、音画、杀进程与实体设备仍待。

2026-11-01 国标课程窗口完成：909f8eddccfb42200b9f031058d968b876d39271／tag v0.1.0-competition-mahjong-learning.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-learning.1) id430395104。四章29卡实际导航、独立MCLP/schema23、生产学习备份与固定Owner退休已验。144 JVM证据按输入核对继承，42设备方法47次有效调用、18PNG16不同画面直接查看；双ABI/APK/Manifest及Lint0错24警告。1954完整导出44路径显式提交，源码预发布无APK；其他WIP保留。下一节点先接四座FormalBundle整容器备份，再创建正式宿主及赛事/统计/历史入口；当前公开ledger不能证明过去十五盘私有Native过程，不推造可信胜场或成长。正式强度、全部内容音画、杀进程/实体设备及完整横屏继续。

2026-10-31 虎羊本地双人存储窗口完成：7123ffd2b6d024979f6641594dd1aa0c76d7057f／tag v0.1.0-tiger-goat-storage-lifecycle.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-tiger-goat-storage-lifecycle.1) id429861244。正式本地双人页面与完整备份共用固定Owner/代次门禁，恢复后旧页退役，返回等待排空与Native释放；失败凭据不重复释放。99同源JVM（72+27分段）、21设备方法/25采纳调用（19同源前置+6最终）、双字号30原图/18不同画面已直接检查；双ABI/APK/Manifest/Lint0错23警告。1920完整导出、17明确路径，schema22不变，无二进制附件，未清默认数据，字体与动画设置恢复。下一共享窗口接国标4章29卡独立学习事实、专属持久化/完整备份与页面；旧共享四步不授予新教材完成，不以未认证胜场解锁。国标正式宿主/备份生产接线、虎羊AI宿主及全部棋种完整内容/音效/强度/横屏/杀进程/实体设备继续，原目标active，其他WIP与象棋旧槽保留。

2026-10-31 国标Room后端窗口完成：923623af9afbaa0c42d3cd0a89ff40d2d66f6612／tag v0.1.0-competition-mahjong-formal-room.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-room.1) id429699238。MCTX统一仓库、实际Room桥/Native准入、Owner/epoch/revision、显式迁移与四座Bundle已验；公共导出/替换在读adapter/清表前拒绝全部异常座位，DELETE触发器锁定顺序。11组120正式JVM、24设备方法/24调用、6PNG/4不同画面直接检查，双ABI/APK/Manifest/Lint0错23警告。1907完整导出、31路径显式提交，schema22未变，无APK附件；未清默认数据，字体1.0。生产Formal工厂、可信学习/胜场、旧写者退休封源、整库四座提交后发布和三Route仍待，不把QA提示或数据库重开当真实教程/支付/全场/杀进程。下一串行接虎羊本地双人存储与页面退休；国标4章29卡独立MCLP模型16私有JVM已冻结待持久化，旧共享四步不自动授予完成。完整内容/音效/强度/横屏/实体设备与全项目目标继续，其他WIP及象棋旧槽保留。

2026-10-31 国标schema22窗口完成：4a8a050bcf50f78c770209b1ecb9da27018e057b／tag v0.1.0-competition-mahjong-formal-schema.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-competition-mahjong-formal-schema.1) id429685600。schema22/同步DAO/空表迁移与正式槽库存已接，旧21实体和MCMT不变；缺适配器时任意归属行阻断漏导和替换清表。6组57正式JVM、23设备方法/25调用、双字号12PNG/8不同画面直接检查通过，双ABI/APK/Manifest/Lint0错23警告。1877完整导出、13路径显式提交，无APK附件；原AVD关闭后保数据冷启动，未清默认数据，字体1.0。下一接正式RoomStorage/Bridge、可信权限、旧writer屏障与明确迁移、整容器四座恢复；尚未发布Bundle须补棋种前缀并枚举实际viewer拒绝越界行后才能注册。当前原始3MB BLOB/CAS不冒充有效MCTX或正式宿主验收。方棋棋谱/完整控件、虎羊Owner及完整内容/音效/棋力/实体设备仍待，完整目标active，其他WIP与象棋旧槽保留。

2026-10-31 方棋可信成长窗口完成：19b3fb8126c99ba8d161ad3c8361c5b783a6d751／tag v0.1.0-lanzhou-fangqi-ranked-growth.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-fangqi-ranked-growth.1) id429387407。可信成长同Room事务核对方棋完整来源，旧Outcome保留不授分，删谱保留首次结果，正式返回刷新首页/个人中心；异常边界不泄漏checked异常至普通棋种VM。23不同JVM（6最终＋17同源继承）、30设备方法/32调用（含21围棋回归）、8PNG/6不同画面直接检查通过；双ABI/APK/Manifest/Lint0错23警告。1868完整导出、14路径显式提交，schema21不变，无APK附件，未清默认数据。下一串行审国标正式Room桥/schema22与整容器备份接线；方棋棋谱列表/详情和完整控件继续单列，虎羊Owner私有模块仍冻结待集成。AI强度、完整内容/音效、全横屏、错误页与实体设备未验；完整目标active，象棋旧槽与其他WIP保留。

2026-10-31 方棋正式入口窗口完成：d95266b99537e5cd925d241bb64d9d12bc43db51／tag v0.1.0-lanzhou-fangqi-formal-entry.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-fangqi-formal-entry.1) id429368165。正式人机入口与绑定来源writer已接；81不同JVM（14最终＋67同源继承）、最终28设备调用/17不同方法、3次冷恢复/5次专用QA进程终止、27PNG/21不同画面直接检查通过；双ABI/APK/Manifest/Lint0错23警告，schema21不变。1860完整导出、32路径显式提交，无APK附件，未清默认数据。下一方棋成长投影/棋谱浏览及完整控件；国标完整备份批量闭包31私有JVM、虎羊存储Owner15私有JVM已冻结，均尚待Root公共集成/真实设备验收，国标仍预留schema22。AI强度、完整内容/音效、全横屏与实体设备未验，完整目标active；象棋旧槽与其他WIP保持原样。

2026-10-30 方棋正式存储窗口完成：45931de68b364f63d91ba658a370571e5781b898／tag v0.1.0-lanzhou-fangqi-ranked-storage.1／[源码预发布](https://github.com/xiaokeb/Master-of-Chess-Strategy/releases/tag/v0.1.0-lanzhou-fangqi-ranked-storage.1) id429039786。schema21、正式创建/检查点CAS/首次终局/删除标记和完整Native伴随备份已接生产，旧中文棋谱ID按严格UTF-8保留。250不同JVM（30最终＋220同源继承）、29设备方法/31接受调用（5最终备份＋26未受影响前置/界面）、18PNG/14独特画面直接检查通过；最终双ABI/APK/Manifest/Lint0错22警告。视觉来自fqrk2未改变的UI源码及先前APK，未清应用数据，字体1.0。1841文件完整导出、53路径显式提交，其他WIP未混入。下一按依赖接方棋正式人机入口和保留VM确认链路；国标Room桥仍预留schema22。成长、完整内容、音效/提示、AI强度、完整横屏/正式局杀进程及实体设备另验，全项目目标保持active。象棋旧评测与其他棋种WIP保留，公共文件/构建/ADB/Git继续统筹串行。

2026-10-29正式入口：兰州 `3bf420e`／tag `v0.1.0-lanzhou-mahjong-entry.1`／Release427946886已推送。87同源JVM、双ABI/APK/Manifest/Lint0错22警告、18设备方法/21已验调用及26原PNG/18不同画面通过，1802全树/27路径核验；构建和设备均成功结束，字体1.0、未清默认数据、索引空。菜单/十课/简单新局/续局已接，高难度仍待可信来源。下一共享窗口按依赖推进已冻结方棋正式来源/账本/备份（schema21预留），国标正式Room桥为22预留；兰州可信创建/终局/结算先做专属设计，不抢已分配schema。象棋r4无搜索证据及其余棋种专属WIP保持原样，不运行旧评测、不混提未验文件，公共文件/构建/ADB/Git继续Root串行。

2026-10-29学习节点：`9cd0639`／tag `v0.1.0-lanzhou-mahjong-learning.1`／Release427892179已推送，schema20及独立十课/生产备份/精确重试/退休返回闭合。69正式JVM、20设备方法/22调用、28原PNG/24不同画面、1785全树/28路径通过，字体1.0、未清默认数据，构建和设备作业均成功结束。下一串行审可信资格与正式菜单；旧四课/未认证胜场不解锁。方棋/国标未实施schema预留为21/22，旧段20/21属历史；两者专属WIP及象棋r4无搜索证据保留，未混入本tag。公共文件/构建/ADB/Git由Root串行协调。

2026-10-29当前：兰州Host `4f6c0c5`／tag `v0.1.0-lanzhou-mahjong-host.1`／Release427825778已发布，35正式JVM、13设备方法/24调用、12原PNG/8画面、1763全树/20路径通过。构建与设备均成功结束，字体恢复1.0、默认数据未清；正式菜单/教程资格未接。下一兰州独立十课存储/备份及资格；方棋正式账本与棋谱边界、国标统一Room桥仍为待集成专属冻结，schema20/21尚未注册。象棋producer无搜索r4证据保留，未启动真实搜索。公共文件/构建/ADB/Git继续统筹串行，不混提未验WIP。

2026-10-26 当前：象棋观察工具 `0b787dd`／tag `v0.1.0-xiangqi-latency-observation.1`／Release424199962已发布，1743全树/8路径和29明确来源测试通过。producer r4无搜索目标541检查＋11设备调用通过，仍未发布/未真实搜索。Lz安全宿主r5私有88项冻结，Root生产工厂已私有编译，正在准备真实Room/JNI/牌桌视觉与正式构建；不启旧教程/菜单。方棋创建/首终局/Native重放/两表行层各自私有冻结，预留schema20但尚未注册；国标统一正式Room桥新专属窗口已分配，必要schema21仍是提案，不修改现有DB。构建/ADB/Git全部Root串行；完整棋种未交付。

2026-10-26 19:47当前：兰州原生/完整存储 `49ec2db`／tag `v0.1.0-lanzhou-mahjong-native-storage.1`／Release424183711已发布。1734全树/60实际路径、123同源JVM、最终19＋继承7设备、5原生目标、106故障注入/6654检查与原版负例、8共享视觉已验；schema19不变。无在途Gradle/NDK/ADB作业，索引为空；先前审批额度故障已恢复，路径计数拒绝未写入索引。

当前专属窗口互不冲突：兰州修正式牌桌宿主的严格Store/epoch/退出/bot前缀；方棋实现正式人机身份和首终局可核验收据；象棋实现独立真实诊断producer代码，不启动choose、NNUE、G1或终止作业。Root串行公共接口、集成构建/设备与Git；国标v4和虎羊AI宿主继续按既有队列保留。当前三个窗口均非完成声明，新源重新冻结后再安排真实集成。

2026-10-25 17:21当前：方棋学习UI `41d05c3`／tag `v0.1.0-lanzhou-fangqi-learning-ui.1`／Release423284267已发布。正式49JVM、双字号14学习调用、两次真实进程恢复和39图覆盖、1681全树/16路径已验；fqlh1原文错误视觉问题及未完成脚本保留。当前无在途Gradle/NDK/ADB作业。

下一公共窗口：方棋正式人机创建/首次终局来源与资格接入；兰州严格Admission/Gate/Room27私有JVM及完整备份19私有JVM已冻结，仍须真实JNI/SQLite/生产工厂集成。象棋纯耗时分析独立源已交付15私有测试，未装配producer/执行器，无搜索授权。国标v4、虎羊宿主按原专属队列保留；公共文件与Git串行，不混提新WIP。

2026-10-25 16:30当前：象棋G0 `4e03d2f`／Release423236069与方棋学习存储 `d1fab2e`／Release423253795已各自推送tag；后者schema19/97JVM/16设备/10图通过，1668全树证明完成。当前无在途Gradle/NDK/ADB测试；Root接下来学习正式导航/资格装配，专属宿主仍在补同DB Native lease及退出边界。兰州严格Admission/epoch/Room27私有JVM已冻结，真实JNI/Room/生产备份另排；不把69字符ID套进象棋/Fq64限制、不用LZSR默认行辅助列补额度。国标v4/虎羊AI宿主按原独立队列保留。象棋下一真实诊断producer/协议未实现，不启动搜索；所有公共文件/构建/设备/Git继续Root串行。

2026-10-25 11:17当前：方棋fqsp3已完成正式本地入口、Native/JNI、完整历史Room和生产备份工厂，节点 `f3f9236`／`v0.1.0-lanzhou-fangqi-local-session.1`／Release423121486已推送；1633全树证明、79JVM、双ABI/Lint、设备/双字号/实际进程恢复均验，保留共享截图超时与定向复核。无在途Gradle/NDK/ADB作业。Root下一审象棋G0进度契约（21私有测试），不得据侧写启动新搜索；并行专属源码仍按独立文件边界。方棋学习/资格、国标v4正式数据/备份、兰州24倍v2正式App兼容、虎羊AI宿主均按依赖排队；本次发布未带其他WIP，不等待六棋种共同节点。
