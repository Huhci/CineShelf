# CineShelf

一个基于 Trakt 的 Android 影片轨迹应用：把观看记录整理成类似 Steam 游戏库的海报墙，滑动即可浏览所有看过的电影和剧集，并提供列表、播放统计、深浅主题及莫奈风格配色。

- 应用名：**CineShelf**（中文名「影片轨迹」）
- 包名：`io.github.huhci.cineshelf`
- 版本：**0.3.1**（versionCode 5）
- 系统要求：Android 8.0+（minSdk 26），targetSdk 36
- 技术实现：纯 Java + Android Framework，**零第三方依赖、无 AndroidX、无 RecyclerView、无 Gradle**，由仓库内的 `build.ps1` 调用 Android SDK 命令行工具直接构建

---

## 一、直接安装

当前版本 APK 位于：

```
docs/downloads/CineShelf-v0.3.1.apk
```

安装方式（任选其一）：

1. 把 APK 传到手机（微信/QQ 文件传输、网盘、数据线均可），点击安装并允许「安装未知来源应用」。
2. 手机开启 USB 调试后，用 adb 安装：

```powershell
adb install -r ".\docs\downloads\CineShelf-v0.3.1.apk"
```

> 这是使用本地构建密钥签名的 APK（APK Signature Scheme v2/v3，应用本身关闭可调试标记）。构建脚本会在本机的 `keystore\debug.keystore` 不存在时自动生成；该签名文件不会提交到 GitHub。同一台电脑上重新构建会复用本地签名，可直接覆盖升级；如果删除了本机 `keystore` 目录，需要先卸载旧版再安装新 APK。

首次启动若未登录，会看到登录页；已登录状态下再次打开应用会直接进入「库」页。

### GitHub Pages 项目页

仓库内的 `docs/` 是 CineShelf 的静态项目主页，包含功能介绍、界面截图和当前版本 APK。

- GitHub 仓库：<https://github.com/Huhci/CineShelf>
- 在线主页：<https://huhci.github.io/CineShelf/>
- GitHub Release：<https://github.com/Huhci/CineShelf/releases/tag/v0.3.1>

该仓库已在 **Settings → Pages** 中设置为从 `main` 分支的 **`/docs`** 目录发布。页面不依赖构建工具或外部 CDN，截图和下载文件都保存在仓库内。

---

## 二、登录与进入方式

登录页上方是固定 3 列的 13 张电影/剧集海报墙（原 12 部演示作品 + 《黑客帝国》），排布为 `4 / 0.5+3+0.5 / 4`：第 1、3 列各 4 张完整海报逐行对齐；第 2 列为顶部半张 + 3 张完整 + 底部半张。三列最顶端和最底端严格对齐，第 2 列 3 张完整海报的垂直中心分别对准第 1、3 列相邻海报空隙中心；顶部半张显示海报下半部分，底部半张显示海报上半部分。背景为跟随系统的纯白 / 纯黑；底部登录区只保留「使用 Trakt 登录」与「先逛逛演示模式 →」两个入口，不显示 CineShelf 文字、Logo 或任何 Client ID / Client Secret / Token 输入框，也不提供「绑定 API」或「用户名查看」。

### 方式 A：直接登录 Trakt（OAuth Device Code Flow，推荐）

Client ID 已内置在应用中（无需 Client Secret），使用 Trakt 官方设备码流程（Redirect URI 为 `urn:ietf:wg:oauth:2.0:oob`）：

1. 在登录页点击「使用 Trakt 登录」。
2. 应用向 Trakt 申请一次性设备验证码，自动打开带验证码的深链接 `https://auth.trakt.tv/activate/{user_code}`，Trakt 页面会尝试预填验证码；页面下方仍显示完整链接、验证码与剩余有效期倒计时（可点「打开带验证码的 Trakt 链接」再次打开浏览器）。
3. 在浏览器里登录 Trakt，输入页面上的验证码并点击授权。
4. 回到应用，页面显示「等待授权…」，应用按 Trakt 返回的间隔自动轮询。授权完成后自动跳转主界面并开始同步。
   - 验证码通常 10 分钟有效；过期、被拒绝、网络异常等都会给出提示，可点「取消授权」后重新获取。
   - Access Token 过期（一般 7 天）时会自动用 Refresh Token 续期（Trakt 的 refresh_token 单次有效，刷新后同时保存新的 access_token 与 refresh_token；刷新过程加锁，避免并发请求重复使用）。

### 方式 B：演示模式

登录页底部「先逛逛演示模式 →」无需任何凭证即可进入主界面，展示 7 部电影 + 5 部剧集（共 211 集）的内置演示数据，以及最爱 5 部、待看 6 部和全部内置热播示例。联网时海报从 TMDB 图片 CDN 加载，离线时显示按标题生成的渐变占位海报。演示数据不会写入离线库缓存，退出后回到登录页。

> 演示数据中的影片为硬编码示例条目，仅用于预览界面和交互。

---

## 三、主界面与底部悬浮导航

登录后是单 Activity 的三页外壳，通过底部**悬浮导航栏**切换：

| 页签 | 内容 |
|---|---|
| **库** | 统计卡、筛选与排序、3 列海报墙、同步状态、详情弹层 |
| **列表** | 我的最爱、待看列表、最近热播（Trakt 按需分页，电影与剧集混合按热度排序） |
| **设置** | 账号卡、立即同步、跟随系统/浅色/深色、Monet 柔和配色、底部导航自动隐藏、关于与退出登录 |

- **自动隐藏**：页面向下拉时导航栏平滑收起，向上拉时恢复显示；回到顶部附近也会显示。此行为可在「设置 → 底部导航自动隐藏」关闭（关闭后导航栏常驻）。
- **返回键**：在「列表」或「设置」页按返回键先回到「库」页，再按一次才退出应用。
- **切换后保留**：切换主题色 / 深色模式会 `recreate()` 重建界面，通过 `onSaveInstanceState` 保留当前页签、筛选条件与排序方式。

### 1. 库页

- **顶部用户与统计卡**：圆形 Trakt 头像、用户名、同步时间与刷新按钮；统计卡使用 2.05:1 的横版比例（手机上约 185dp 高,比上一版 1.85:1 矮约 10%），用户名与刷新按钮已移入横版海报区域,卡内字体加大并加粗,头像行、概览行与四项统计均匀分布在横版区域内;与设置页账号卡及裁切预览保持同一 2.05:1 比例,逐像素呈现裁剪结果（WYSIWYG）。背景可使用电影海报、剧集季海报或设备上传图片，并可在裁切预览中拖动调整位置；裁切结果铺满背景框，并加遮罩以突出统计数字。
  - **播放次数**：优先读取 Trakt stats 中电影 `plays` 与剧集集数 `plays` 的总和；接口不可用时回退到已同步条目的播放次数。
  - **电影（部）/ 剧集（部）/ 总集数（集）**：分别对应已看电影数量、已看剧集数量，以及 `/sync/watched/shows` 中 `plays > 0` 的去重集数（含特别篇）。
- **筛选 chips**：全部 / 电影 / 剧集，附带数量。
- **排序按钮**：点击循环切换「最近观看 ⇅」「评分最高 ⇅」「年份最新 ⇅」「名称排序 ⇅」（名称按当前界面语言排序）。
- **海报墙**：3 列海报网格，卡片带「电影 / 剧集」角标、评分角标、电影重看次数（如 `×2`）或剧集已看集数角标；标题下方显示年份与时长（剧集显示季数）。海报未加载出来时用按标题生成的渐变色占位海报。
- **详情弹层**：点任意海报打开全屏透明弹层。海报在上方区域居中显示，尺寸较可用区域再缩小 10%，并让海报与信息区之间保留接近左右留白的距离。下方固定信息面板显示标题、评分、元数据和观看记录；简介默认缩略并提供「全文」按钮，点击后只在信息面板内部滚动，面板背景固定。海报周围透明区域会关闭弹层，四周遮罩保持暗色，点击海报本身不会关闭。库页、最爱、待看、热播均显示对应观看记录。中文系统请求中文 Trakt 译文，其他系统语言请求英文译文，缺少翻译时回退原文。
- **同步状态行**：同步中显示进度与文案；首次同步或加载空态只显示转圈进度与提示文案（不再显示投影机图标），同步失败或真正空库时隐藏转圈并显示空态及「重试」按钮。
- **右上角刷新**：立即重新同步。
- **登录过期**：同步或刷新 Token 时若确认会话已失效（401 且无法刷新），自动清理本机会话并回到登录页，顶部提示「登录已过期，请重新登录」。

### 2. 列表页

集中显示三组内容，右上角有刷新按钮；顶部可下拉/滚动的状态行显示同步进度或失败原因：

- **我的最爱**：`GET /users/me/favorites?extended=full`，三列海报网格向下浏览，显示总数。
- **待看列表**：`GET /users/me/watchlist?extended=full`，三列海报网格向下浏览，显示总数。
- **最近热播**：首批从电影和剧集热门接口各读 15 条；用户滚动至约第 24 条时再请求下一批各 15 条，按 `watchers` 降序合并展示。海报接近屏幕时才开始加载。
- 最爱 / 待看接口为无类型路径，应用逐条解析 `type` 字段（`movie` / `show`）并按 `X-Pagination-Page-Count` 自动翻页。
- 缺少海报 / 简介的热播条目会懒加载 `/movies/{id}` 或 `/shows/{id}` 详情补全并缓存。
- 点击任意卡片打开同一个详情弹层；列表数据单独缓存为 `files/lists_cache.json`，离线时显示上次同步结果。
- 演示模式下展示 5 部最爱、6 部待看及全部内置热播示例（部分条目无海报，用于展示占位渐变与懒加载位置）。

### 3. 设置页

- **账号卡**：2.05:1 横版卡片（手机上约 185dp 高），圆形 Trakt 头像、用户名、连接状态、立即同步与最近同步时间，中间没有分隔横线；背景与库页统计卡共用同一张已选海报和同一裁切位置。
- **背景海报**：在「设置 → 横版背景海报 → 选择背景海报」中打开海报选择器:顶部有搜索栏,可按标题实时过滤;下方按「我的最爱 → 待看列表 → 观看历史」的顺序分区展示推荐,各分区内按标题字母顺序排列,电影与剧集混合、不再按类型分类,同一作品在多处出现时只保留首次出现的一份。点电影直接进入裁切;点剧集通过 Trakt 公开季接口拉取各季海报并弹出季海报网格（每行 3 个,带海报预览与集数）,选择某一季后进入裁切。也可从设备上传图片后裁切。裁切预览与统计卡、账号卡同为 2.05:1（`HeroFrameLayout`，比上一版矮约 10%），因此裁剪完看到的就是卡片显示的。选择结果（作品、季号、季海报 URL、裁切焦点）保存在本机并在重启后恢复；切换电影或上传图片时会清理季状态。
- **立即同步**：同时触发库与列表同步。
- **退出登录**：弹出自定义确认弹层（跟随当前主题配色，浅色模式下也不会变回系统白底），确认后清空本机登录凭证、库/列表缓存、详情缓存和海报缓存，尽力调用 Trakt 撤销接口，并回到登录页；外观偏好（深色模式、主题色、自动隐藏开关）会保留。
- **显示模式**：支持跟随系统、浅色、深色三种模式；跟随系统时随 Android 系统外观自动切换。
- **动态取色预览**：提供薰衣草、雾蓝、鼠尾草、浅青、暖沙五种低饱和 Monet 风格色调。
- **底部导航自动隐藏**：开关，默认开启。
- **关于 CineShelf**：版本号、数据来源（Trakt API v2 观看记录与海报路径）、开源项目（Android Open Source Project、JSON-java (org.json)）、统计口径（播放次数 / 电影 / 剧集 / 集数）。

---

## 四、外观与图标设计

- **启动图标**：奶油色底（`#F7F4E9`）配蓝、绿、淡紫三张错落海报卡片的图标；同时提供各密度 PNG（mdpi 48 至 xxxhdpi 192，含圆形版本与 108dp 自适应前景 PNG）和 `mipmap-anydpi-v26` 自适应图标（纯色背景 + 前景层），在 Android 8.0+ 桌面、应用抽屉与旧版启动器中均可正常显示。
- **胶片元素**：胶片齿孔分隔线（`FilmStripView`），列表页分区标题带胶片色条。
- **排版**：使用 Android `sans-serif` / `sans-serif-medium` 无衬线字体，统一字重与行距；卡片采用克制圆角、细描边与柔和阴影。
- **双主题 + 程序化调色**：`values/colors.xml` 与 `values-night/colors.xml` 提供中性色；Monet 风格色调与派生 Drawable 由 `Palette` / `Skin` 生成。`ThemeManager` 支持跟随系统或显式浅色/深色。

---

## 五、数据流与缓存

1. 打开主界面先读取上次同步的离线快照（`files/library_cache.json`）立即显示；若距上次同步超过 10 分钟或首次使用则后台自动同步。列表页第一次打开时读取 `files/lists_cache.json`，过期则自动同步。
2. 库同步：`GET /users/settings`（验证账号并读取用户名与 VIP 状态）→ 电影 `GET /sync/watched/movies?extended=full&page=N&limit=250`；剧集 `GET /sync/watched/shows?extended=full,progress&specials=true&page=N&limit=100`，按响应头 `X-Pagination-Page-Count` 翻页直到最后一页；追加 `GET /users/{id}/stats` 读取播放次数（失败则回退本地条目播放次数）。
3. 列表同步：我的最爱、待看列表与电影/剧集热播分页读取后合并排序；热门内容不设固定数量上限。
4. 请求头包含 `trakt-api-version: 2`、`trakt-api-key: <内置 Client ID>`、`Authorization: Bearer <Access Token>`。遇到 401 时若有 Refresh Token 会同步刷新后重试一次。
5. 若条目缺少海报路径，懒加载 `GET /movies/{id}?extended=full` 或 `GET /shows/{id}?extended=full`，详情缓存为带 `zh`/`en` 语言后缀的 `files/details/*.json`；海报图片缓存为 `files/posters/*` 并配内存 LruCache；WebP 路径自动补全 `https://`。
6. 横版背景：统计卡 / 账号卡可使用电影海报、剧集季海报或上传图片；剧集季海报来自公开接口 `GET /shows/{id|slug}/seasons?extended=full`（仅需 `trakt-api-version` 与 `trakt-api-key`），按季号排序并跳过无海报的季。选择时先在带搜索栏的选择器中按「我的最爱 → 待看列表 → 观看历史」分区（区内按标题字母序、电影剧集混合不分类）定位作品,选择后在 2.05:1 的裁切预览中拖动图片，焦点坐标保存在 `SharedPreferences`，再通过 `SmartCropImageView` 以相同焦点和相同比例显示在统计卡与账号卡中（`HeroFrameLayout`）。网络海报仍使用图片缓存，上传图片复制到应用私有目录；图片解码最大宽度为 1280。

### 隐私与本地存储

- 凭证（内置 Client ID、OAuth Token、Refresh Token、用户名）只保存在应用私有 `SharedPreferences`（`trakt_library_prefs`，`MODE_PRIVATE`），不会上传到除 Trakt 官方接口及海报图片 CDN 以外的服务器。裁切分析只在设备本地执行；应用不要求用户填写 TMDB API Key。
- 已关闭系统备份（`allowBackup=false`）和明文 HTTP（`usesCleartextTraffic=false`）。
- 只申请了 `INTERNET` 一个权限。
- 退出登录会清空上述登录凭证与全部缓存；外观偏好会保留。想彻底清除也可在系统设置里对应用「清除存储空间」或卸载。

---

## 六、从源码构建

### 环境要求

- Windows + PowerShell 5.1+
- JDK 17 或更高（`javac` / `jar` / `keytool` 可用；也可用 `JAVA_HOME` 指定）
- Android SDK：
  - `platforms/android-36/android.jar`（脚本会自动退回到已安装的最高版本）
  - `build-tools/36.1.0`（需包含 `aapt2`、`zipalign`、`lib/d8.jar`、`lib/apksigner.jar`）
  - 环境变量 `ANDROID_HOME` 或默认路径 `%LOCALAPPDATA%\Android\Sdk`
- Python 3（仅用于把 `classes.dex` 追加进 APK，见 `tools/add_dex.py`；可用 `-Python` 指定路径）

### 构建命令

```powershell
cd "D:\AI projects\TraktPosterLibrary"
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

可选参数（默认 `VersionCode=5`、`VersionName="0.3.1"`）：

```powershell
.\build.ps1 -JdkHome "C:\Program Files\Java\jdk-17" -SdkRoot "C:\Android\Sdk" -Python "D:\Python\python.exe" -VersionCode 5 -VersionName "0.3.1"
```

> 如果 JDK 在 `C:\Users\<你>\AppData\Local\Temp\opencode\jdk\...` 这类上级目录下，脚本会自动向下寻找包含 `bin\javac.exe` 的子目录，无需手动指定。

### 构建流程（`build.ps1` 内部步骤）

1. `aapt2 compile --dir app\src\main\res -o build\res.zip`
2. `aapt2 link` → 生成 `build\base.apk` 与 `build\gen\...\R.java`（minSdk 26 / targetSdk 36）
3. `javac -encoding UTF-8 -source 8 -target 8 -bootclasspath android.jar` 编译 Java 源码（含生成的 `R.java`）
4. `jar` 打包 → `d8 --debug --min-api 26 --lib android.jar` 生成 `classes.dex`
5. `tools\add_dex.py` 把 `classes.dex` 写入 APK
6. `zipalign -f 4` 对齐
7. 若 `keystore\debug.keystore` 不存在则用 `keytool` 生成（storepass/keypass `android`，alias `androiddebugkey`）
8. `apksigner sign` 签名，`apksigner verify` 校验，输出 `dist\CineShelf-v0.3.1.apk`

每次构建都会清空并重建 `build\` 目录，keystore 会被保留。脚本对每个外部命令都检查 `$LASTEXITCODE`，失败时以非零退出码结束。

### 项目结构

```
TraktPosterLibrary/
├─ build.ps1                      # 无 Gradle 构建脚本
├─ tools/add_dex.py               # 将 classes.dex 写入 APK 的小工具
├─ keystore/debug.keystore        # 调试签名密钥（首次构建自动生成）
├─ dist/CineShelf-v0.3.1.apk
└─ app/src/main/
   ├─ AndroidManifest.xml
   ├─ java/io/github/huhci/cineshelf/
   │  ├─ LoginActivity.java       # 登录页：直接登录 Trakt（设备码）/ 演示模式
   │  ├─ MainActivity.java        # 主界面：库 / 列表 / 设置三页与底部悬浮导航
   │  ├─ DetailSheet.java         # 底部详情弹窗（跟随主题）
   │  ├─ Repository.java          # 同步调度、离线缓存、会话代际防写回
   │  ├─ TraktClient.java         # OAuth、Token 刷新、分页拉取、统计/列表/热播/详情解析
   │  ├─ TraktApi.java            # HttpURLConnection 封装与错误映射
   │  ├─ Prefs.java               # 凭证、身份与外观偏好持久化
   │  ├─ Caches.java              # library_cache / lists_cache / details / posters
   │  ├─ LibraryData.java / ListsData.java / MediaItem.java
   │  ├─ PosterAdapter.java       # 海报网格适配器（库页与热播网格共用绑定逻辑）
   │  ├─ PosterImageView.java / ImageLoader.java
   │  ├─ DemoData.java            # 演示数据（库 + 列表 + 热播）
   │  ├─ BaseActivity.java / ThemeManager.java / Palette.java / Skin.java
   │  ├─ Ui.java / FilmStripView.java / MaxHeightScrollView.java
   │  └─ TokenResponse.java / DeviceCode.java
   └─ res/                        # values(+night) / drawable / layout / anim / mipmap-anydpi-v26 / mipmap-*dpi PNG
```

---

## 七、常见问题排查

| 现象 | 原因与处理 |
|---|---|
| 点击「使用 Trakt 登录」提示网络错误 | 手机无法连接 `auth.trakt.tv`；检查网络或代理后重试 |
| 首页红字「同步失败：没有权限访问（403）」 | Trakt 应用配置或权限异常；确认网络正常后点刷新重试，仍失败可重新登录授权 |
| 提示 Access Token 无效或已过期（401） | 令牌过期（一般 7 天）。设备登录会自动用 Refresh Token 续期；若 Refresh Token 也已失效，会回到登录页提示重新登录 |
| 首页红字「同步失败：无法连接服务器，请检查网络后重试」 | 手机无网络或 Trakt 不可达；点击刷新或空态「重试」；已缓存的库仍可浏览 |
| 刚登录后首页为空 | 说明该 Trakt 账号的观看记录为空（没点过「看过」或没有 scrobble 记录）；在 Trakt 上标记看过后点右上角刷新 |
| 播放次数与 Trakt 页面不一致 | 优先使用 stats 中的电影 plays + 剧集 episodes plays；接口失败时使用已同步记录中的播放次数，重新同步即可更新 |
| 热播里有条目显示渐变占位图 | 该条目的 Trakt/TMDB 元数据没有海报（或图片 CDN 暂时无法访问）；打开详情时会尝试懒加载补全海报 |
| 海报不显示，只有渐变占位图 | 图片 CDN（image.tmdb.org）暂时无法访问；重新进入列表页或点刷新重试 |
| 统计卡背景裁切位置不理想 | 在「设置 → 横版背景海报」重新选择电影海报、剧集季海报或上传图片，然后在预览中拖动到合适位置 |
| 提示「登录已过期，请重新登录」 | Refresh Token 已失效或被撤销，重新走一遍 Trakt 登录即可 |

---

## 八、已验证内容与已知限制

**已在 Windows + Android 模拟器（Medium_Phone_API_36.1，Android 16 / API 36，1080×2400）实机验证：**

- 调试构建完整通过：`aapt2` → `javac` → `d8` → `zipalign` → `apksigner sign/verify`，APK 版本 0.3.1（versionCode 5）。
- 登录页：13 张不同海报按 3 列 `4 / 0.5+3+0.5 / 4` 排布，三列顶底对齐、半张裁切方向正确；白/黑系统背景、底部登录区无品牌文字与图标，仅保留「使用 Trakt 登录」与「先逛逛演示模式 →」两个入口；使用内置 Client ID 真实请求 `POST https://auth.trakt.tv/oauth/device/code` 成功获得验证码，并自动打开带验证码的 Trakt 深链接 `https://auth.trakt.tv/activate/{user_code}`；海报加载完成、浅色/深色与中英文均已截图核对。
- 首次同步空态：同步中只显示转圈进度与「正在同步观看记录… / 正在准备演示数据…」文案，无投影机图标；加载完成后转圈隐藏。
- 演示模式库页：统计卡显示播放次数、7 部电影、5 部剧集、211 集；3 列海报墙、电影角标 `×2`/`×3`、剧集集数角标、筛选 chips、排序按钮、全部海报正常加载。
- 设置页账号卡横版区：改用与主页统计卡相同的主题遮罩（浅色亮遮罩+深色文字、深色暗遮罩+白字），切换深/浅模式即时跟随，不再常驻深色。
- 海报与翻译加载：同一海报 URL 的并发请求合并为一次下载/解码且过期结果不再回填；翻译按标题合并为一次请求、独立线程池、失败 5 分钟内不再重试；海报选择器仅加载可视区域附近的海报/详情/翻译；图片超时缩短。模拟器 monkey 压力点击共 670 次，进程存活、崩溃日志为空。
- 横版选择器：顶部搜索栏可按标题实时过滤（英文演示数据搜 `Dune` 只命中 1 部）;无关键词时按「我的最爱 → 待看列表 → 观看历史」分区展示,区内按标题字母顺序、电影与剧集混合不分类。
- 主页横版：用户名、同步状态与刷新按钮已移入横版海报区域,卡内字体加大加粗,头像行/概览行/四项统计均匀分布,深色模式下刷新图标仍清晰可辨。
- 横版背景海报：电影（星际穿越）直接裁切；剧集《绝命毒师》经 Trakt 公开季接口拉取到特别篇 + 第 1–5 季，选择第 2 季裁切后保存，预览框与统计卡/账号卡比例均为 2.05:1（实测裁切预览约 918×448、账号卡 996×486），裁剪画面与卡片显示一致；重启后选择结果（绝命毒师 · 第 2 季 · 手动裁切）与画面恢复正常。
- 底部悬浮导航：三页切换正常；向下滚动时导航栏收起、向上滚动/回到顶部时恢复；在设置中关闭「自动隐藏」后滚动时导航栏保持常驻。
- 列表页：我的最爱与待看列表三列海报网格、最近热播三列网格（混合电影与剧集，含热度角标与占位海报）；滚动隐藏/恢复导航正常。
- 详情弹层（深浅主题下均检查）：海报、类型/评分角标、本地化类型标签、观看记录三栏、最近观看时间、缩略简介、「全文」按钮、「在 Trakt 查看 ↗」与关闭按钮布局正常，配色跟随当前主题与强调色。海报与固定信息面板之间保留留白；点击「全文」后简介只在信息面板内滚动，区域外内容被裁切。
- 设置页：账号卡、立即同步、退出登录自定义确认弹层（深色与主题配色一致）→ 确认后回到登录页且外观偏好保留；深色 / 浅色模式切换、5 套主题色切换（已验薰衣草与雾蓝，深浅双主题组合）均即时生效并保留当前页签。
- 启动图标：在模拟器应用抽屉中目视确认奶油底蓝、绿、淡紫三张错落海报卡片图标显示完整。
- 已登录状态下重启应用直接进入主界面；退出后（演示会话）重新启动回到登录页。

**未能在本机端到端验证的部分：**

- 真实 Trakt 账号完成设备授权后的完整链路（`/users/settings`、`/sync/watched` 全量分页、`/users/{id}/stats` 播放次数、真实 `/users/me/favorites` 与 `/users/me/watchlist` 分页、`/movies/trending` 与 `/shows/trending` 实网数据、退出登录时远端 `revoke`）。
- 这些路径均按 Trakt 官方 API 文档实现，并在开发阶段核对过响应结构；首次使用真实账号时如遇到异常，可对照上表或提供错误文案再排查。

---

## 许可证

CineShelf 使用 [MIT License](LICENSE) 开源。
