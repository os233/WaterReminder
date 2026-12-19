# 后台提醒与 ROM 行为

这一节是后台提醒可靠性的实测结论，也是几条刻意设计的出处。仓库主页见 [README](../README.md)；
「提醒不响」的排查入口在 [KNOWN_ISSUES.md](KNOWN_ISSUES.md)。

**保活是反的。** 提醒一律走 `setExactAndAllowWhileIdle`（能穿过 Doze），并且刻意不引入
常驻前台服务。曾经为「后台到点不响」改成 `setAlarmClock`，2026-09-21 真机实测证明**没用**：
realme UI 会把后台应用的闹钟**整体搬到 3 天后**（`dumpsys alarm` 里 `whenElapsed` 被直接改写，
前台时又原样搬回来），换哪个 API 都一样 —— 却要付出「状态栏常驻闹钟图标」的代价，所以回滚了。
不引入前台服务的理由：进程活着会被 ROM 冻结，冻结后投递被丢弃；进程不在时，系统才会为
投递闹钟把它冷启动起来，那条路径反而可靠。

**OPPO 系（OPPO / realme / 一加）的 3 天延后。** 2026-09-21 在 realme RMX3800 / realme UI 16 上
实测：不加「允许完全后台行为 + 自启动」两项时，退到后台的闹钟会被整体搬到 **3 天后**
（`dumpsys alarm` 里 `whenElapsed` 被直接改写），表现就是「后台到点不提醒，回到应用才补上」；
加上之后延后立刻消失。
该白名单状态**无法探测**（加与不加，`dumpsys` 里没有任何标志位变化，
`isIgnoringBatteryOptimizations()` 也一直是 `true`），所以提醒设置弹窗里
常驻显示这两个入口，不会因为「看起来已放行」而隐藏 —— 那正是旧版电池优化提示失效的原因：
条件永不成立，用户永远看不到。**别把 `isIgnoringBatteryOptimizations()` 当成「后台已放行」的判据。**

**2026-10-15 复测：开机补排是成功的，被搬走的是「补排之后的那条闹钟」。** 同一台
realme RMX3800（realme UI 16.1.0 / Android 16，构建 `RMX3800_16.0.10.500(CN01)`）上的完整时间线，
用来把「广播没到」与「广播到了但闹钟被改写」区分开：

1. 开启提醒（1 小时）→ `AlarmManager` 出现 `AlarmReceiver` 的 `RTC_WAKEUP` 闹钟，
   `origWhen` = 排程时刻 + 1 小时；
2. **重启设备且不打开应用** → 该闹钟重新出现，`origWhen` 与重启前**逐位一致**（说明 `BOOT_COMPLETED`
   收到了、`restoreAlarmIfNeeded` 的幂等补排生效、prefs 里的原定时刻没被推后），
   但同一行的 `policyWhenElapsed` 多出 `adjustment=+3d0h55m31s589ms`、`whenElapsed` 变成 +3 天 ——
   **补排成功后 ROM 立刻把闹钟搬走**；
3. **打开应用回到前台** → 同一条闹钟 `origWhen` 不变，`whenElapsed` 回到原定时刻附近
   （实测 +57m38s ≈ 原定时刻）—— 前台时又被搬回来；退回后台后 1 分钟内又被改回 +3 天；
4. **在系统里打开「应用耗电管理 → 允许完全后台行为」与「自启动」后再重启、同样不打开应用**
   → 同一条闹钟 `origWhen` 依旧逐位不变，而 `adjustment=--`（不再后移）。
   对照数值：放行前 `adjustment=+3d0h55m31s589ms`，放行后 `adjustment=--` ——
   放行能消除「开机后没打开过应用」这一种情形的后移，与 2026-09-21 的结论一致；
5. **但「放行」不等于永久免疫**：同一次实验里用 `adb shell am kill` 手动清掉仍在后台的进程后，
   约 1 分钟再看又出现了 `adjustment=+3d0h39m47s877ms`（单次观察；第二次因应用在前台、`am kill`
   未生效而没复现）。该后移看起来是按应用当前状态动态重算的，所以「进程被清理后是否还会被后移」
   **尚无定论** —— 对外话术只承诺「放行后重启/后台不再被推迟」，不要承诺任何情况都不会被推迟。

所以用户看到的「重启后不提醒、手动打开应用后再关闭后台就正常」，成因是第 2/3 步的差别，
不是应用侧漏了广播或漏了补排。期间进程被 ROM 以 `o-kill(2)`（退出信息 `reason=13`）反复清理，
从最近任务划掉则是 `remove task`；这些清理**不会**让应用进入 `stopped` 状态
（`dumpsys package` 里始终 `stopped=false`），与上面 force-stop 那条是两回事。

诊断命令（**先看系统，别看日志**）：

```bash
adb shell "dumpsys alarm | grep -n 'com.example'"                     # 闹钟在不在、何时触发、是否被 adjustment 后移
adb shell dumpsys package com.example.waterreminder | grep stopped    # 是否被 force-stop
adb shell dumpsys activity exit-info com.example.waterreminder | grep -E "reason=|o-kill|o-stop"
```

判读要点：`policyWhenElapsed` 里的 `adjustment=+3d…` 就是被后移的证据；
`origWhen` 是否等于「补排前记下的值」用来区分「补排没跑」与「补排跑成功但被 ROM 搬走」。

**同一台机器上 `adb logcat -s WaterReminder` 取不到应用自身日志。** 2026-10-15 实测：启动应用后
立刻按 tag 过滤为空，而该 ROM 的日志流量控制是开着的（`persist.logd.flowctrl.on=1`）。具体原因
尚未确认，所以排查「提醒不响」时以 `dumpsys alarm` 为准，日志只作辅助。

**两个入口的可用性（2026-10-15 实测，realme UI 16.1.0）**：`ACTION_POWER_USAGE_SUMMARY` 能直接落到
`com.oplus.battery/...PowerConsumptionActivity`（应用耗电管理页，与代码里 `openOplusPowerConsumption`
的做法一致）；「自启动管理」对应的组件 `com.oplus.battery/...startupapp.view.StartupAppListActivity`
在该 ROM 上**已不存在**（`am start` 报 `Activity class ... does not exist`，不只是权限问题），
所以自启动这一项只能继续用文案写路径、让用户手动导航。

**「从来没提醒过」的另一种表现：被系统 force-stop。** ROM 在后台直接 force-stop 应用后，
AlarmManager 里所有闹钟与 PendingIntent 会被一起清掉，且被 force-stop 的应用处于 `stopped` 状态，
**任何广播都唤不醒它**（连 `BOOT_COMPLETED` 也不行），只能靠用户手动再打开一次应用。
诊断方法：`adb shell dumpsys package <pkg> | grep stopped`
与 `adb shell dumpsys activity exit-info <pkg>`（`reason=13` + `description=... due to o-stop`
即为被系统强停）。

**电池优化（非 OPPO 系）。** 应用被系统强制停止（厂商的一键清理、智能省电）后，已排好的闹钟会
一起被清掉，而唯一的恢复入口是「重新打开应用」—— 这期间不会有任何提醒。未加入电池优化白名单时
Doze / App Standby 仍会推迟闹钟，非 OPPO 系机型的提醒卡片会显示「未关闭电池优化，可能不提醒」，
弹窗里提供「关闭电池优化」按钮直接拉起系统对话框；不开也能用，只是提醒可能不准时。
