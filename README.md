# 汐听 · Tidelilt (Android)

<p align="center">
  <img src="asmr_logo.svg" width="160" alt="汐听的潮线标识" />
</p>

> **THIS REPOSITORY AND ITS CONTENT WERE GENERATED 100% BY AI.**

## 汐听播放器

汐听基于 EaraAsmrPlayer 二次开发，支持本地音频、在线作品、液态玻璃播放界面、ASMR 均衡器和逐轨中文字幕。

- **本地收听**　从主页进入「本地库」，播放下载或导入的作品。
- **生成字幕**　在「设置 → 翻译配置」选用语音识别模型并配置翻译 API，然后在本地作品详情生成字幕。
- **分享字幕**　主页的「社区音频上传」自动检测应用生成的译文及本地音轨旁的同名 LRC、SRT 或 VTT 文件。已绑定 RJ 号的作品按编号分组，点音频对应的字幕文件名即可上传分享。手动上传时输入 RJ 号，再选择音轨和 LRC、SRT 或 VTT 文件。
- **在线听字幕**　在播放页点右上角的字幕图标。选「社区字幕」查看当前作品和音轨的译本，或点「从手机选择字幕」导入 LRC、SRT、VTT 文件。
- **使用译本**　在作品详情的「社区字幕」选择已发布的译本，可按使用人数或好评排序。

---

## 汐听界面截图

截图来自在 Android 14 模拟器中运行的汐听 1.5.10 发布版。库中展示的是「雨夜电台」演示音频和字幕。

| 主页 | 播放页 | 同步字幕 |
| :---: | :---: | :---: |
| <img src="example_screen/tidelilt-home.png" width="240" alt="汐听主页，显示本地库和社区音频上传入口" /> | <img src="example_screen/tidelilt-player.png" width="240" alt="汐听播放页，显示音频格式、当前字幕和玻璃播放控件" /> | <img src="example_screen/tidelilt-lyrics.png" width="240" alt="汐听全屏字幕页，高亮当前字幕" /> |

| 本地库 | 作品详情 | 音效面板 |
| :---: | :---: | :---: |
| <img src="example_screen/tidelilt-library.png" width="240" alt="汐听本地库里的雨夜电台" /> | <img src="example_screen/tidelilt-album.png" width="240" alt="汐听作品详情和本地音轨列表" /> | <img src="example_screen/tidelilt-effects.png" width="240" alt="汐听玻璃音效面板中的响度均衡和场景效果" /> |

| 平板横屏字幕 |
| :---: |
| <img src="example_screen/tidelilt-tablet-lyrics.png" width="640" alt="汐听平板横屏布局下的同步字幕页" /> |

---

## Features

- 基于 Media3 (ExoPlayer) 的高保真音频播放
- Jetpack Compose + Material 3 构建的现代 UI
- 响应式界面：适配手机竖屏、手机横屏与平板大屏布局
- 本地音轨库管理：专辑/音轨视图、网格/列表切换、快速筛选与搜索、自定义下载目录
- 播放列表与收藏夹，支持分组整理
- 在线作品发现：支持 DLsite、asmr.one 与 jp-asmr 搜索、收录筛选、排序和作品详情浏览；jp-asmr 纯数字作品使用 UN 编号，DMM 的 d_ 编号使用 UND 标识，详情默认打开 jp-asmr
- 个性化推荐：搜索页“猜你喜欢”支持连续换一批，专辑详情支持相似作品推荐
- 同步歌词（LRC/VTT/SRT），支持独立字号调节与悬浮歌词覆盖层
- 设备端日文字幕生成与 AI 翻译，支持字幕任务管理与错误恢复
- 耳机音频效果：均衡器、混响、增益、虚拟环绕、左右声道平衡、空间化
- 双声道频谱可视化，专为双耳音频内容优化
- 切片标记与 A–B 循环：在进度条上标记片段，拖拽微调、预览切片
- 后台下载与离线持久化，支持合并已有本地作品
- ASMR 收听面板：收听时长、活跃热力图、历史时间线与热门内容
- 一起听在线人数与匿名收听统计
- 封面自动取色与深浅主题联动，支持 OLED 防烧屏像素平移保护
- 视频播放支持常见格式及 m3u8 流
- 睡眠定时器、通知栏后台播放控制与应用内版本更新

---

## Downloads

[下载汐听 Android APK](https://github.com/haojiwang076-gif/junhengqi/releases/download/eara-asmr-eq-latest/EaraAsmrPlayer-ASMR-EQ.apk) · [版本记录](CHANGELOG-ASMR-EQ.md)

---

## Content Sources（内置）

- **DLsite（抓取）**
- **DLsite Play 曲库**
- **asmr.one API**

请负责任地使用，遵守适用的法律及服务条款。

---

## Disclaimer

- 本项目**非官方产品**，与任何平台、商店或品牌无关。
- 代码可能包含 **Bug、未完成实现或安全问题**。用于生产环境前请仔细审查。
- 你须自行确保遵守所有适用的第三方服务法律及条款。
- **不提供任何保证**，使用风险自负。

---

## AI Generation Notice

本仓库（包括文档和代码变更）标注为 **100% AI 生成**。强烈建议进行人工审查。
