# 喝水提醒 WaterReminder

[![Latest Release](https://img.shields.io/github/v/release/os233/WaterReminder)](https://github.com/os233/WaterReminder/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84)

一个开源、无广告、无账号、本地隐私存储的 **Android 喝水提醒与饮水记录应用**（Kotlin + Material 3）。支持快捷打卡、桌面小组件、多饮品补水折算、定时提醒与免打扰、年度热力图统计及 CSV 导出；也可以开启「潮汐湾」，让不同日子的记录慢慢填满一座小海湾。

[项目官网](https://os233.github.io/WaterReminder/) · [使用说明](docs/USAGE.md) · [设备验收清单](docs/ACCEPTANCE.md)

## 旧版界面存档

下图保留旧版布局供对照。以下功能说明对应当前开发源码，正式安装包功能以发布说明为准。

| 首页 · 浅色 | 首页 · 深色 | 历史与统计 |
| --- | --- | --- |
| ![首页浅色](docs/images/home-light.png) | ![首页深色](docs/images/home-dark.png) | ![历史页](docs/images/history-light.png) |

## 功能亮点

- **快速记录**　首页切换五种饮品，轻点容量完成记录。三档容量可修改，也可自定义 1–5000 ml。提醒和宽桌面组件共享三档容量，快捷记录固定为水。
- **折算补水**　按记录保存的系数折算，先汇总再取整。目标支持手动设置，历史达标按当前目标回算。折算仅供日常参考。
- **潮汐湾**　默认关闭。开启后按不同记录日解锁六种海洋伙伴，可选择一位显示在首页和组件。中断没有惩罚，超额没有奖励。
- **历史**　近七天与上七天对比、月历、年度热力图和逐日明细。支持撤销删除和 CSV 导出。
- **提醒**　每 1、2 或 3 小时提醒，支持跨午夜免打扰、温柔文案与授权状态提示。实际投递受系统和厂商策略影响。
- **桌面组件**　按尺寸显示单键、三键或详情入口，每个实例可分别设置主题、单键容量和伙伴。
- **外观**　Material 3 海湾主题、深浅色、可选系统动态配色、减少动画、触觉反馈和宽屏布局。
- **更新**　校验清单、正式包来源与 SHA-256。下载完成后需前台确认安装，并检查包名和版本。

## 下载

- 官网：<https://os233.github.io/WaterReminder/>（首页 / 下载 / 使用文档 / 更新日志 / 隐私政策）
- 最新版本从 [GitHub Releases](https://github.com/os233/WaterReminder/releases) 获取
- 系统要求：Android 8.0（API 26）及以上

## 快速上手（开发者）

```bash
git clone https://github.com/os233/WaterReminder.git
# Android Studio 打开根目录，Gradle Sync 完成即可运行；或纯命令行：
export JAVA_HOME=/path/to/jdk-17
./gradlew assembleDebug
```

环境要求与完整构建说明见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

## 隐私

记录和可选资料保存在应用私有空间。应用不主动上传这些数据，联网用于检查更新与下载 APK。Android 可能依系统设置备份或迁移数据，CSV 由用户选择保存位置。详见 [/privacy/](https://os233.github.io/WaterReminder/privacy/)。

## 文档

| 文档 | 内容 |
| --- | --- |
| [docs/USAGE.md](docs/USAGE.md) | 完整功能清单与使用说明（记录 / 目标 / 提醒 / 小部件 / 导出 / 更新） |
| [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) | 环境要求、构建、项目结构、数据模型、技术栈 |
| [docs/RELEASE.md](docs/RELEASE.md) | 发布流程（维护者）、版本 Manifest 契约、应用内更新原理、CI |
| [docs/BACKGROUND.md](docs/BACKGROUND.md) | 后台提醒与国产 ROM 行为的实测结论 |
| [docs/KNOWN_ISSUES.md](docs/KNOWN_ISSUES.md) | 已知问题与局限（「提醒不响」排查入口） |

## 许可证

本项目基于 [MIT License](LICENSE) 开源。
