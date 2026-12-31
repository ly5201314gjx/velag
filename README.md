<div align="center">

<img src="app/src/main/res/drawable-nodpi/velag_logo.png" width="132" alt="velag 浏览器">

# velag（浏览器）

**轻快、纯净、会呼吸的液态玻璃浏览器**

<img src="https://img.shields.io/badge/版本-2.4.4-1E6BFF?style=flat-square" alt="版本">
<img src="https://img.shields.io/badge/Android-12%2B-2EE6D6?style=flat-square" alt="Android 12+">
<img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin">
<img src="https://img.shields.io/badge/内核-Chromium%20WebView%20%2B%20WebKit%20兼容层-0A84FF?style=flat-square" alt="内核">
<img src="https://img.shields.io/badge/许可证-GPL--3.0-30D158?style=flat-square" alt="许可证">

[功能特性](#-功能特性) · [2.4.4 更新](#-244-更新亮点) · [安装](#-安装) · [构建](#-构建) · [项目结构](#-项目结构)

</div>

---

## ✨ 简介

**velag（浏览器）** 是一款为 Android 打造的液态玻璃风格浏览器。界面、毛玻璃卡片、动效与按压回弹全部使用 Jetpack Compose 手写实现，页面渲染由系统自带的 Chromium WebView 完成，并内置 WebKit 兼容层负责页面适配与自动兜底切换。

- 🧊 **液态玻璃材质**：底部栏、菜单、设置卡片、自动填充提示共享同一套玻璃折射与清晰度
- 🐾 **iOS 式 q 弹反馈**：按下回弹、长按下压、松开过冲，配合触感反馈
- 🧭 **顺手的标签与工具栏**：可定制工具栏、分组标签、长按拖拽排序
- 📖 **阅读模式插件**：小说、文章、新闻页自动识别，一键进入清爽阅读
- 🔒 **本地优先**：广告拦截、隐私保护、密码与表单自动填充全部在本机完成
- 🀄 **简体中文界面**：翻译 `zh` 强制启用，另保留 English / Türkçe / Deutsch / Español

> 说明：**Lg 自研内核** 是建立在 Chromium WebView 之上的内核调度与兼容层（Chromium 负责渲染，WebKit 兼容层负责适配与兜底），并非独立浏览器内核。应用与 Google、Apple、Microsoft 均无关联。

---

## 🚀 功能特性

### 🧊 液态玻璃界面

| 模块 | 说明 |
| --- | --- |
| 液态玻璃底部栏 | 悬浮 / 停靠两种形态，自动收起，滚动时可隐藏 |
| 设置卡片 | 与底部栏同源的玻璃材质和清晰度，统一强调色，跟随「玻璃清晰度」设置 |
| 迷你提示卡片 | 自动填充、资源嗅探、阅读模式提示均为小巧的玻璃浮卡 |
| 启动动画 | 飞鸟标志弹簧入场、呼吸光晕、环形进度、向前放大淡出 |

### 🏠 起始页与资讯

- 问候语、收藏网站、常访问、阅读清单、书签与资讯流，可自由开关
- 多套柔和背景与卡片取色，支持浅色 / 深色
- 资讯源与主题可选，按阅读偏好生成「为你推荐」
- 长按收藏图标即可拖动排序

### 🔎 地址栏与菜单

- 输入前展示最近 / 常访问；输入时联想站点、热门网址与历史搜索
- **••• 菜单**：书签、历史、下载、页面查找、阅读模式、翻译、听网页、嗅探、分享等
- 菜单功能块支持 **长按上下拖动排序**，顺序自动持久化
- 快捷操作行支持 **长按左右拖动排序**，顺序自动持久化

### 🗂️ 标签与工具栏

- **标签切换器**：全部 / 无痕 / 分组筛选，多选后批量分组、收藏、分享、关闭
- 标签 **分组与固定**，重启后保留标签及其前进后退历史
- **工具栏自定义**：按钮位置、长按行为、菜单快捷行均可调整
- 地址栏支持顶部 / 底部切换，可选标签栏

### 📖 阅读模式

- 内置「**阅读模式**」插件，默认开启，可在 扩展 → 内置插件 中开关
- 自动识别文章、新闻与小说章节页，左下角弹出迷你「阅读模式」卡片
- 点按进入清爽排版：可调字体（衬线 / 无衬线 / 等宽）、字号、背景、行宽与行距
- 支持朗读（播放 / 暂停 / 倍速），可随时拖选高亮与添加笔记
- 自动过滤正文区域外的广告、导航与推荐模块

### 🔐 隐私与安全

- 广告与追踪拦截，支持按站点开关
- 弹窗与重定向防护、跟踪参数清理
- 按站点设置：JavaScript、桌面模式、广告、相机 / 麦克风 / 定位、字号、Cookie
- 无痕标签：不出现在截图与切换器中，可用指纹 / 锁屏保护

### 🔑 自动填充与密码管理

- 保存 / 更新登录信息，登录框下方玻璃下拉直接填充
- 强密码生成建议、弱密码与重复密码提示
- CSV 导入（Chrome、Edge、Firefox、Bitwarden 等）
- 保存与填充表单内容；迷你玻璃提示卡自动避开输入框所在区域

### ⬇️ 下载与扩展

- 下载列表、搜索、重命名、分享、删除，通知栏进度与暂停 / 续传
- 资源嗅探：识别视频、音频、HLS / DASH 流并内置播放器
- 用户脚本与简单 Chrome 扩展，内置扩展商店

### ⚙️ 常用设置

- **启动浏览器时**：上次打开的页面 / 主页（起始页）/ 每次询问
- 选择「主页」启动时**不会清除任何标签页**，只把起始页切到最前
- 主题模式、强调色、玻璃折射、玻璃清晰度、触感反馈等

---

## 🆕 2.4.4 更新亮点

- 🖼️ **全新图标与名称**：飞鸟标志替换桌面图标、自适应图标与启动页图标，应用更名为 **velag（浏览器）**
- 🚀 **全新启动动画**：跟随新图标的弹簧入场、蓝青呼吸光晕与环形进度
- 🏠 **主页启动保留标签**：启动选「主页」不再清空其他标签页，并复用空白起始页不重复新增
- 🫧 **更强的 q 弹手感**：所有可点组件按压缩放加深，松开明显回弹过冲；长按继续下压并触发触感
- 📖 **阅读模式插件**：自动识别小说 / 文章 / 新闻，迷你玻璃卡片一键进入阅读模式
- 🧊 **设置全面玻璃化**：设置卡片统一液态玻璃材质与清晰度，图标统一强调色
- 💾 **自动填充迷你卡片**：密码 / 表单提示改为与嗅探卡片同款的迷你玻璃浮卡，自动避开输入框
- 🎛️ **菜单功能块长按排序**：功能块支持长按上下拖动调整顺序，并持久保存

---

## 📥 安装

1. 前往 [**Releases**](https://github.com/ly5201314gjx/velag/releases) 下载最新 APK
2. 在手机上打开 APK，按提示允许「安装未知应用」
3. 要求 **Android 12（API 31）** 及以上（液态玻璃的 RenderEffect 模糊依赖 Android 12+）

> 覆盖安装旧版本可直接保留数据；首次从其他包名切换需重新登录网站。

---

## 🛠️ 构建

环境要求：JDK 17、Android SDK（compileSdk 37 / targetSdk 37）、Android Studio Ladybug 或更新版本。

```bash
# 运行单元测试（Robolectric + Compose UI 测试）
./gradlew :app:testDebugUnitTest

# 构建调试包
./gradlew :app:assembleDebug

# 构建发布包（未配置签名时使用调试证书）
./gradlew :app:assembleRelease
```

发布包输出路径：`app/build/outputs/apk/release/app-release.apk`

本地签名可在项目根目录放置 `keystore.properties`（已被 `.gitignore` 忽略，不会上传）。

---

## 🧱 技术栈

| 类别 | 使用 |
| --- | --- |
| 语言 | Kotlin |
| UI | Jetpack Compose + Material 3 |
| 页面渲染 | Android Chromium WebView + WebKit 兼容层 |
| 媒体 | Media3 ExoPlayer（HLS / DASH / 渐进式视频） |
| 本地存储 | SharedPreferences + SQLite + 本地文件 |
| 测试 | JUnit4 + Robolectric + Compose UI Test |
| 最低系统 | Android 12（API 31） |

---

## 🗂️ 项目结构

```text
app/src/main/
├── java/com/example/liquidsurf/
│   ├── MainActivity.kt          # 入口：启动模式、会话恢复、主题
│   ├── data/                    # 设置、书签 / 历史、下载、密码库、会话等
│   ├── ui/                      # 浏览器界面与各类玻璃卡片、设置页、阅读模式
│   │   ├── glass/               # 液态玻璃绘制（模糊、折射、着色器）
│   │   └── theme/               # 颜色、字体、玻璃参数
│   └── web/                     # 标签模型、WebView 引擎、广告拦截、嗅探、扩展
├── res/
│   ├── drawable-nodpi/          # velag 图标与启动标识
│   ├── mipmap-*/                # 启动器图标
│   └── values*/                 # 中英文等字符串资源
└── assets/                      # 内置广告 / 追踪域名列表
```

---

## 🧾 权限说明

| 权限 | 用途 |
| --- | --- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 浏览网页、下载、资讯与更新检查 |
| `CAMERA` / `RECORD_AUDIO` | 仅在网页主动请求且用户同意后使用 |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | 仅在网页主动请求且用户同意后使用 |
| 通知 | 下载进度与完成提醒 |
| 安装未知应用 | 应用内更新与下载 APK 安装 |
| 指纹 / 锁屏 | 无痕标签、密码查看与导出的本机验证 |

所有权限均按需申请，可在系统设置中随时收回。

---

## 📄 许可证

本项目基于 [GNU General Public License v3.0](LICENSE) 开源。

你可以使用、修改和分享本软件；分享的版本须继续以相同许可证开源。

<div align="center">

**velag（浏览器）** · Lg 自研内核-sr 浏览器

</div>
