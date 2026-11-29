# 小米真机围棋与国标麻将验收

Xiaomi 25042PN24C、ARM64、API 37，使用设备原有的 100% 字号。150% 字号已有 Pixel 7 Pro 模拟器验收。

- 围棋占用点和立即回劫均显示提示并保持 Room 检查点，随后的合法落子成功保存。
- 九路左边分支从共同第四手开始，六手末端由真实 KataGo 执黑续弈，存档保留原始六手。
- 国标麻将三番报和训练验证罚分反馈、错误无奖励、首通保存和正式赛果隔离。
- 原 Debug 包上完成第十五盘结算，终止专用进程后恢复同一赛事，从首屏进入第十六盘，累计分和归档数一致。

真机日志记录了 Activity 后台启动拦截。前三项使用 ADB 前台启动仅供该次验证的 Debug 宿主，入口受系统 DUMP 权限保护。测试 APK 沿用原产物，结束后恢复原 Debug 主包并核对散列。[Android Activity 安全](https://developer.android.com/guide/components/activities/secure-bal) · [验收清单](../releases/manifests/v0.1.0-android-xiaomi-go-mahjong.1.json)
