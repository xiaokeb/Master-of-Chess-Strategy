# 国标麻将点选出牌后进程恢复

专项使用独立的中等难度 WMO 对局。由原生引擎确认起始手牌存在合法的人工弃牌。测试活动只打开项目专用 UUID 数据库，牌桌使用正式界面和 Room 存档，并以原生重放读取已提交的牌局。

## 设备验收

1. 使用独立 UUID 运行 `com.masterofchessstrategy.games.competition_mahjong.data.CompetitionMahjongFormalProcessInstrumentedTest#seedWmoMediumDiscardTable`，通过 `mahjong_process_token` 传入 UUID。
2. 启动 `CompetitionMahjongFormalProcessCheckActivity`，以 `owned_database` 传入 `competition-mahjong-process-qa-<UUID>.db`，并将 `inspect_discard` 设为 true。读取 `files/competition-mahjong-process-qa/<UUID>.json`，核对数据库、专用进程 PID、对局编号及合法弃牌。
3. 根据初始收据的 `selectable_discard_index` 点选 `competition_mahjong_hand_tile_<index>`，核对存档散列未变，在牌桌内滚动至 `competition_mahjong_confirm_discard` 后点击。等待新收据显示散列已经变化，并以原生待响应牌及本席弃牌列表核对 `selectable_discard_tile` 对应的弃牌。保存此时的收据。
4. 仅终止已核对属于该测试的 `:competition_mahjong_formal_qa` 进程，确认旧 PID 消失。重新启动相同活动，传入相同 UUID 和开关。新收据须来自不同 PID，且对局编号、盘号、已结算盘数、分数、原生弃牌、存档及快照散列与终止前相同。以原生弃牌和散列比对检测恢复时的重复出牌。

Pixel 7 Pro 模拟器以 100% 字号通过本专项。点选未改写存档；确认后原生弃牌列表新增一张且与选牌一致。测试进程更换 PID 后，恢复的弃牌、分数、盘号和两项存档校验散列均一致。Debug APK、测试 APK 和 Release Manifest 构建通过，Lint 为 0 错误、25 警告。实体设备待验收。
