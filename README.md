# 喝水提醒 · WaterReminder

一个开源、无广告、无账号、本地隐私存储的 **Android 喝水提醒与饮水记录应用**（Kotlin + Material 3）。支持快捷打卡、桌面小组件、多饮品补水折算、定时提醒与免打扰、年度热力图统计及 CSV 导出。打开「潮汐湾」，在有记录的日子里遇见海洋伙伴。

**[下载正式版](https://os233.github.io/WaterReminder/download/)**　·　[官网交互预览](https://os233.github.io/WaterReminder/)　·　[使用指南](docs/USAGE.md)　·　[更新日志](https://github.com/os233/WaterReminder/releases)

[![开发版界面示意。左侧是带海景进度和三档容量的今天页，中间是深色的七天统计，右侧是潮汐湾伙伴图鉴。](docs/images/preview.jpg)](https://os233.github.io/WaterReminder/)

> 图中是按开发版布局制作的网页示意，使用示例数据。正式安装包的功能以 [Release 说明](https://github.com/os233/WaterReminder/releases) 为准。

## 从第一杯开始

需要 **Android 8.0（API 26）或更高版本**。无需账号，没有广告。第一次打开可以跳过引导，直接记录。

1. **记一杯**　在「今天」选择水、茶、咖啡、果汁或气泡水，点常用容量。也能自定义 1–5000 ml，记错可撤销。
2. **设提醒**　按需选择每 1、2 或 3 小时提醒，晚上可以跨午夜免打扰。在通知和桌面组件上能直接记水。
3. **看变化**　点日历回看近七天、月历和年度热力图。在历史页可逐笔查看、删除或导出全部记录。

[如何折算饮品](docs/USAGE.md#记一杯)　·　[提醒不响时怎么查](docs/KNOWN_ISSUES.md)　·　[桌面组件与外观](docs/USAGE.md#桌面组件与外观)

## 潮汐湾

在「设置 → 外观与陪伴」里开启。每个有记录的日期算一天，既往记录也计入。无需连续打卡，多喝不会提前解锁。

| 第 1 天 | 第 3 天 | 第 7 天 | 第 14 天 | 第 30 天 | 第 60 天 |
| :---: | :---: | :---: | :---: | :---: | :---: |
| ![小蝠鲼](docs/images/bay_ray.webp) | ![塔螺](docs/images/bay_shell.webp) | ![金色小鱼](docs/images/bay_fish.webp) | ![海星](docs/images/bay_star.webp) | ![珊瑚](docs/images/bay_coral.webp) | ![海胆](docs/images/bay_urchin.webp) |
| 小蝠鲼 | 塔螺 | 金色小鱼 | 海星 | 珊瑚 | 海胆 |

点选图鉴中已发现的伙伴，选择「在首页陪伴我」。桌面组件使用静态图。**开发版**还支持在海景上左右滑动，旋转查看 3D 模型。开启「减少动画」后，水波、气泡和伙伴的自动动作会暂停。

## 数据与隐私

记录和可选资料保存在应用私有空间。应用不主动上传这些数据，联网用于检查更新和下载 APK。Android 可能按系统设置备份或迁移数据。CSV 保存到你选择的位置，**目前不能导回应用**。

[隐私政策](https://os233.github.io/WaterReminder/privacy/)　·　[安装与更新](docs/USAGE.md#安装与更新)

## 本地开发

安装 JDK 17 或 21 和 Android SDK 36，设置 `JAVA_HOME` 并配置 SDK 位置。用 Android Studio 打开仓库根目录，或在 PowerShell 里运行以下命令。

```powershell
git clone https://github.com/os233/WaterReminder.git
Set-Location WaterReminder
.\gradlew.bat assembleDebug testDebugUnitTest
```

官网是 `docs/` 下的静态页面，[可直接在本地预览](docs/DEVELOPMENT.md#预览官网)。

| 想了解的内容 | 入口 |
| --- | --- |
| 环境、构建与项目结构 | [开发与构建](docs/DEVELOPMENT.md) |
| 通知权限、精确闹钟与厂商限制 | [后台提醒](docs/BACKGROUND.md) · [已知问题](docs/KNOWN_ISSUES.md) |
| 模拟器、真机与升级回归 | [设备验收清单](docs/ACCEPTANCE.md) |
| 发布流程、更新清单和 GitHub Pages | [发布与维护](docs/RELEASE.md) |

<details>
<summary>查看旧版界面存档</summary>

[浅色首页](docs/images/home-light.png) · [深色首页](docs/images/home-dark.png) · [历史页](docs/images/history-light.png)

</details>

## 许可证

基于 [MIT License](LICENSE) 开源。
