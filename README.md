# BooruGlass · 琉璃图集

轻量化多图源二次元图库浏览与批量下载工具，同步提供 **Windows 便携桌面端**（纯 Go + Win11 原生 DWM / Edge WebView2，无 Electron）与 **Android 原生端**（Kotlin + Jetpack Compose）。

> 成品安装包请直接前往 [GitHub Releases](https://github.com/R-sopII/BooruGlass/releases) 下载（Windows 单文件 `.exe` / Android `.apk`）。

## 界面预览

| 动态水波纹首页（浅色） | 多 Tag 无边框瀑布流与编号勾选 |
| :---: | :---: |
| ![动态水波纹首页](docs/screenshots/pc-home.png) | ![多 Tag 无边框瀑布流](docs/screenshots/pc-masonry.png) |

| 深色分屏原图预览与中英标签 | 液态玻璃「筛选与视图」浮层 |
| :---: | :---: |
| ![深色分屏原图预览](docs/screenshots/pc-split-preview.png) | ![液态玻璃筛选浮层](docs/screenshots/pc-filter-popover.png) |

## 核心特性

- **iOS 液态玻璃（Liquid Glass）视觉与动效**
  - 无边框等比瀑布流（Masonry Flow）与水波纹动态首页，浮岛导航栏支持**点击 + 滑动拖拽**双模切换，支持浅色 / 深色 / 毛玻璃多主题与背景透明度调节。
  - PC 端点击作品自动展开右侧分屏预览面板并居中锁定当前卡片，支持滚轮缩放、拖拽看细节与上滑挤压查看完整标签；Android 端支持卡片原点缩放灯箱、双指缩放与 GIF/MP4/WebM/Ugoira 动图播放。
- **多图源适配器**
  - 内置 **Danbooru / Yande.re / Safebooru / Sakugabooru**，按各图站能力自动适配可用分级（`G / S / Q / E`）与 API 标签槽位。
- **多 Tag 智能查询 + 8.2 万离线中文词典**
  - 内置 82,000+ 条离线中英 Tag 词典，支持中文直接联想与搜索，双端标签与自动补全实时显示中文译名。
  - 支持空格、中英文逗号 `,`、`、`、`;` 分隔多 Tag，支持 `-排除`（含 `-中文`）、`~tag1 ~tag2` 与 `tagA|tagB` 或查询。
  - 超出站点匿名 API 标签上限时，自动依据离线词典的标签类别（画师 / 角色 / 作品优先）与稀有度挑选最精确 Tag 送入服务器 API，其余宽泛标签在本地自动深度翻页补齐。
- **高效挑图、快捷书签与全局屏蔽**
  - 编号式跨页勾选清单、全选 / 反选 / 清空、全局屏蔽词（支持通配符 `*` 与灯箱一键屏蔽）、快捷搜索书签（PC 悬浮侧栏 / Android 搜索页右滑抽屉，支持一键收藏当前组合）。
  - PC 端额外支持筛选面板与设置页的独立自定义透明插图（拖拽定位、锚点选择、缩放、旋转与水平/垂直翻转）。
- **安全批量下载 & 零 C 盘残留**
  - 支持自定义目录、按搜索词自动分文件夹、同名去重、`.part` 原子写入防损坏、失败项一键重试与系统代理 / 自定义 `HTTP` / `SOCKS5` 代理。
  - Windows 端所有配置、自定义插图与 WebView2 缓存统一存放在 `.exe` 同级目录，不写入 C 盘 AppData。

---

## 目录结构

```text
├── main.go                 # Windows 桌面端入口（Win11 原生窗口 + 内嵌 WebView2）
├── internal/
│   ├── danbooru/           # 多图源适配器、智能多 Tag 规划与本地过滤引擎
│   ├── tagdict/            # 82,000+ 条离线中英 Tag 词典（dict.tsv.gz）
│   ├── downloader/         # 并发下载队列、原子写入与去重管理
│   ├── server/             # 本地 HTTP API 与安全媒体代理
│   ├── nativewin/          # Windows 无边框窗口、DWM Mica/Acrylic 材质封装
│   ├── proxy/              # Windows 系统代理自动读取与自定义代理客户端
│   ├── config/             # 绿色便携配置持久化
│   └── sysdialog/          # Windows 原生目录选择器
├── web/                    # 内嵌前端资源（HTML / CSS / JS）
├── android/                # Android 原生工程（Kotlin + Jetpack Compose + Coil + Media3）
├── assets/icon/            # 双端品牌图标源文件
├── tools/genicon/          # Windows ICO / Android 多分辨率图标生成工具
└── ui-template/            # 可复用液态玻璃设计系统与动效模板
```

---

## 编译指南

### Windows 桌面端（Go 1.22+）

```powershell
# 运行全部单元测试
go test ./...

# 编译轻量化单文件 exe（无黑框，CGO_ENABLED=0）
New-Item -ItemType Directory -Force -Path build | Out-Null
$env:CGO_ENABLED = "0"
go build -ldflags="-H windowsgui -s -w" -o build\DanbooruGrabber.exe .
```

运行后程序会自动在 `exe` 同级生成：
- `build/config/`：配置文件与自定义插图
- `build/cache/webview2/`：WebView2 运行缓存
- 默认下载路径指向系统「图片」文件夹，可在设置中随时更改。

可选命令行参数：
- `-web`：在系统默认浏览器中打开，而非独立 WebView2 窗口
- `-debug`：开启 WebView2 DevTools（支持 F12）

### Android 端（JDK 17 + Android SDK 35）

```powershell
# 使用仓库自带便携构建脚本（自动递增小版本号 0.0.2.x，方便覆盖安装）
powershell -ExecutionPolicy Bypass -File .\android\build_apk.ps1

# 或在 android/ 目录使用标准 Gradle 构建
cd android
gradle testDebugUnitTest assembleRelease
```

---

## 致谢

- 离线中英标签词典参考整理自 `wangjue520/danbooru-zh-dict`
- 本工具仅作为公开图站浏览与个人收藏辅助客户端，请遵守各图站服务条款并尊重画师版权。
