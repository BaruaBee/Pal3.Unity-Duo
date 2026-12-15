# 仙剑三外传 · 问情篇 · 双屏版

**RP Duo Lite Plus · Android ARM64 · 测试版 02**

[返回双屏项目首页](https://github.com/BaruaBee/Pal3.Unity-Duo) · [正传构建与安装](https://github.com/BaruaBee/Pal3.Unity-Duo/blob/rp-duo/Duo/README.md)

当前分支为 `rp-duo-pal3a`，请使用问情篇专用播放器和游戏目录。两作可以同时安装，存档独立。

本版已移除画面顶部的加群和关注提示。部分截图来自上一版，运行信息以新版为准。

上屏用手柄探索，随时在下屏看地图、查看队伍、整理行囊。遇到剧情选择，轻触回答或表情即可继续。可在「更多 → 探索辅助」单独关闭好感预览。

问情篇双屏版基于 [Pal3.Unity v0.88](https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.88) 的 PAL3A 播放器。请自备 [Steam 版《问情篇》](https://store.steampowered.com/app/1536080/) 本地构建。**仓库不提供游戏本体、整合 APK、存档或签名密钥。**

[构建与安装](Duo/README.md) · [双屏源码](Duo/) · [上游中文说明](README.upstream.md) · [Upstream English README](README.en-US.md)

## 双屏实测

| 唐家堡 · 点选主线触发点 | 蜀山 · 预览两位同伴的好感变化 |
| :---: | :---: |
| [![上屏探索，下屏提示走近道士](Duo/Screenshots/duo-explore.png)](Duo/Screenshots/duo-explore.png) | [![上屏显示文字选项，下屏可直接作答](Duo/Screenshots/duo-choice.png)](Duo/Screenshots/duo-choice.png) |

[![母慈子孝支线的上下屏表情与好感提示](Duo/Screenshots/duo-symbol.png)](Duo/Screenshots/duo-symbol.png)

在 Android 15 模拟器上使用测试存档分别截取同场景上屏（1280 × 720）和虚拟下屏（960 × 720），按原比例上下排列。表情场景来自调试构建。点击图片可放大查看。

## 下屏细节

| 人物 · 装备与属性 | 行囊 · 分类与数量 |
| :---: | :---: |
| ![南宫煌](Duo/Screenshots/hero.png) | ![行囊](Duo/Screenshots/bag.png) |
| **地图 · 只显示任务点** | **攻略卷宗 · 地点筛选与续读** |
| ![唐家堡地图](Duo/Screenshots/map.png) | ![章节索引](Duo/Screenshots/guide.png) |
| **文字选择** | **表情回应** |
| ![文字选择](Duo/Screenshots/dialogue.png) | ![表情回应](Duo/Screenshots/symbol.png) |
| **支线 · 母慈子孝** | **逆天改命 · 可选辅助** |
| ![支线位置与触发方式](Duo/Screenshots/side.png) | ![可选的探索和战斗辅助](Duo/Screenshots/assist.png) |

## 功能与验证范围

- 地图按当前层显示可行走区域与角色朝向。收录 110 条主线条件和 53 条支线规则。标记受队伍、故事阶段及实体是否激活影响，自动过场或复杂分支可能没有标记。
- 本地索引包含 28 组文字选项和 12 处表情回应，分别有 3 组和 8 处含直接好感变化。普通教学对话最多 10 项，超过 6 项时分两列显示。
- 离线卷宗 38 节，含主线、迷宫、部分支线与结局。辅助功能包括快速存档、移动速度、物品、资源和战斗倍率。建议保留独立的正常进度。
- 模拟器抽测了开局、读写存档、地图、行囊、人物、攻略和两种下屏选择。未逐条验证所有任务和战斗辅助，尚未在 RP Duo Lite Plus 实机验证手柄焦点、合盖唤醒和长时间运行。

## 致谢与许可

感谢 [Pal3.Unity](https://github.com/0x7c13/Pal3.Unity) 的作者和贡献者，以及 [RP Duo 开发笔记](https://github.com/zjz1012/rp-duo-dev-notes) 的经验分享。代码沿用上游 [GPL-3.0](LICENSE)。游戏名称、美术、音视频、剧情等内容归各自权利人所有。截图仅展示功能，游戏素材不随代码许可授权。请勿上传个人整合包、游戏文件、存档或签名密钥。
