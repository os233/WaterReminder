# 已知问题与局限

这里集中记录当前**已确认、且在现有设计下无法根治或刻意接受**的问题。已修复的历史问题不在此列，
见 [GitHub Releases](https://github.com/os233/WaterReminder/releases) 各版本的更新说明。

## 提醒不响？先按这个顺序排查

建议依次核对以下项目。

1. 应用与提醒渠道的通知权限、精确闹钟状态（Android 12 和 12L 检查「闹钟和提醒」）；
2. OPPO 系（OPPO / realme / 一加）是否打开「应用耗电管理 → 允许完全后台行为」与「自启动」两项；
   未放行时，**即使开机补排成功，ROM 也会把闹钟整体后移 3 天**；
3. 应用是否被系统 force-stop（一键清理、智能省电）：force-stop 后处于 stopped 状态，任何广播
   都唤不醒它，只能重新打开应用恢复（诊断命令见 [后台提醒与 ROM 行为](BACKGROUND.md)）；
4. 免打扰时段是否覆盖了当前时间。

诊断命令与判读方法见 [BACKGROUND.md](BACKGROUND.md)：

```bash
adb shell "dumpsys alarm | grep -n 'com.example'"                     # 闹钟在不在、何时触发、是否被 adjustment 后移
adb shell dumpsys package com.example.waterreminder | grep stopped    # 是否被 force-stop
adb shell dumpsys activity exit-info com.example.waterreminder | grep -E "reason=|o-kill|o-stop"
```

抓诊断日志：`adb logcat -s WaterReminder` —— 闹钟触发、补排、免打扰跳过、更新下载与校验的
关键分支都会打到这里，报障前请先移除个人数据、设备标识和本机路径。但 **2026-10-15 实测在
realme UI 16.1.0 上取不到应用自身日志**（疑似被 ROM 的 `logd` 流量控制丢弃，
`persist.logd.flowctrl.on=1`），该机型上以 `dumpsys alarm` 为准。

## OPPO 系 ROM 后台冻结闹钟（无法根治）

- **现状**：2026-09-21 在 realme RMX3800 / realme UI 16 上实测，未加白名单时后台应用的精确闹钟
  会被整体搬到 3 天后（`dumpsys alarm` 里 `whenElapsed` 被改写），换任何闹钟 API 都一样。
- **2026-10-15 复测（同机型，realme UI 16.1.0 / Android 16）**：把「补排」与「被搬走」拆成两步确认 ——
  重启后**不打开应用**时，`AlarmManager` 里确实有 `AlarmReceiver` 的闹钟且 `origWhen` 与重启前逐位一致
  （`BOOT_COMPLETED` 收到了、补排成功了），但 `policyWhenElapsed` 出现 `adjustment=+3d0h55m31s589ms`；
  打开应用回到前台后 `origWhen` 不变而 `whenElapsed` 回到原定时刻。结论：**失效点不是开机补排，
  而是未放行时 ROM 对后台闹钟的改写**，所以「手动打开应用才能响」不能靠改代码消除。
- **2026-10-15 放行验证**：打开「允许完全后台行为 + 自启动」后再重启（同样不打开应用），同一条闹钟
  `adjustment` 从 `+3d0h55m31s589ms` 变为 `--`、`whenElapsed` 回到原定时刻 —— 放行能消除这一种情形的后移。
- **未定论**：同一次实验里用 `am kill` 清理后台进程后约 1 分钟，`adjustment=+3d…` 又出现
  （单次观察，未复现）。因此「放行是否对『进程被清理后』同样生效」仍待确认，
  不要向用户承诺「任何情况下都不会被推迟」。
- **缓解**：应用内常驻显示「允许完全后台行为 + 自启动」引导，实测打开后延后立刻消失。
  白名单状态无法探测，所以引导不会按「看起来已放行」隐藏。
- **为什么无法根治**：厂商 ROM 行为，没有公开开关；常驻前台服务保活已被实测证明无效
  （进程活着反而被 ROM 冻结，冻结后投递被丢弃），故不引入。

## force-stop 后提醒静默失效

- **现状**：系统 force-stop 应用时会连同 PendingIntent 清掉所有闹钟，且 stopped 状态收不到
  任何广播（含 `BOOT_COMPLETED`）；而 prefs 里的提醒开关仍是「开启」，界面看着正常。
- **缓解**：每次启动、开机与覆盖安装时按 prefs 记的原定时刻幂等补排（`restoreAlarmIfNeeded`），
  不会把提醒往后推。
- **边界**：两次打开应用之间到期的提醒无法补 —— 平台行为，应用侧无解。

## 设备行为需要单独验收

- 纯 JVM 测试覆盖清单、下载任务身份和安装条件。系统下载、未知来源授权、FileProvider、Android 签名检查与安装仍需真机走通。检查时间戳只能证明取到了有效清单。
- 计划时间是闹钟目标时刻，免打扰会跳过本次通知。系统省电、渠道被禁用或强行停止都可能影响投递。强行停止后需重新打开应用。
- 桌面组件依赖系统回调、应用恢复和写入刷新。系统周期为 30 分钟，休眠或桌面限制可能推迟午夜换日。过小布局仅显示详情入口。
- Android 备份取决于设备和系统设置。CSV 是可读导出，应用暂不支持导入。详见[验收清单](ACCEPTANCE.md)。

## 历史版本号重置

旧版 1.4.0 的 versionCode 为 7，曾高于重置初期的构建。Android 按整数版本码判断升级。当前源码的版本码已超过 7，升级仍须同一包名及兼容签名。遇到冲突先保留原应用与数据，核验所下载的包。
