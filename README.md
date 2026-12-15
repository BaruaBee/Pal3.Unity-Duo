# 仙剑三 · 问情篇 | RP Duo Lite Plus 双屏版

上屏用手柄探索和战斗，下屏查看地图、整理行囊。遇到剧情选择时，轻触下屏就能作答。《问情篇》还支持表情回应和好感预览。

| 游戏 | Android ARM64 | 源码分支 | 本地构建 |
| --- | --- | --- | --- |
| [仙剑奇侠传三](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo) | 测试版 06 | [`rp-duo`](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo/Duo) | [正传构建与安装](https://github.com/BaruaBee/Pal3.Unity-Duo/blob/rp-duo/Duo/README.md) |
| [仙剑奇侠传三外传 · 问情篇](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo-pal3a) | 测试版 02 | [`rp-duo-pal3a`](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo-pal3a/Duo) | [问情篇构建与安装](https://github.com/BaruaBee/Pal3.Unity-Duo/blob/rp-duo-pal3a/Duo/README.md) |

两作基于 [Pal3.Unity v0.88](https://github.com/0x7c13/Pal3.Unity/tree/v0.88)，可同时安装，存档独立。**仓库不提供游戏本体、原版数据包或整合 APK。** 请自备对应的 Steam 版游戏，按上表选择分支。两作的播放器、游戏数据和构建目录请分开使用。

## 问情篇 · 双屏实测

| 唐家堡 · 点选主线触发点 | 母慈子孝 · 查看好感变化并选择表情 |
| :---: | :---: |
| [![唐家堡上下屏地图联动](https://raw.githubusercontent.com/BaruaBee/Pal3.Unity-Duo/rp-duo-pal3a/Duo/Screenshots/duo-explore.png)](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo-pal3a) | [![支线剧情中的下屏表情选择](https://raw.githubusercontent.com/BaruaBee/Pal3.Unity-Duo/rp-duo-pal3a/Duo/Screenshots/duo-symbol.png)](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo-pal3a) |

[查看问情篇的文字选择、人物、行囊、支线与攻略截图](https://github.com/BaruaBee/Pal3.Unity-Duo/tree/rp-duo-pal3a#下屏细节) · [Steam 版问情篇](https://store.steampowered.com/app/1536080/)

截图来自 Android 模拟器，表情场景使用调试构建。新版已移除画面顶部的加群和关注提示，部分截图仍显示旧版运行信息。

## 仙剑三正传 · 双屏实测

[Steam 版正传](https://store.steampowered.com/app/1536070/) · [上游中文说明](README.upstream.md) · [Upstream English README](README.en-US.md)

| 渝州探索 · 下屏点选任务标记 | 城隍庙对话 · 下屏查看好感变化并作答 |
| :---: | :---: |
| [![上屏景天在赵文昌身旁，下屏地图标出位置并提示与赵文昌交谈](Duo/Screenshots/duo-explore.png)](Duo/Screenshots/duo-explore.png) | [![上屏显示剧情选项，下屏逐项显示回答对好感度的影响](Duo/Screenshots/duo-choice.png)](Duo/Screenshots/duo-choice.png) |

两组画面均来自测试版 05 在 Android 模拟器上运行的测试存档。每组将同一场景的上屏（1280 × 720）和下屏（960 × 720）截图按原比例上下排列。点击图片可放大查看。

## 正传 · 下屏细节

| 剧情对话 · 点选回答与好感预览 | 探索地图 · 支线标记与触发方式 |
| :---: | :---: |
| [![下屏展示三种回答对龙葵好感的影响](Duo/Screenshots/dialogue.png)](Duo/Screenshots/dialogue.png) | [![渝州东部地图上的支线标记](Duo/Screenshots/map.png)](Duo/Screenshots/map.png) |
| **行囊 · 按类别查看物品** | **攻略卷宗 · 按当前地区查阅** |
| [![行囊中的药品和装备](Duo/Screenshots/bag.png)](Duo/Screenshots/bag.png) | [![按地区筛选的离线攻略目录](Duo/Screenshots/guide.png)](Duo/Screenshots/guide.png) |

以上为开发期间在 Android 模拟器上截取的下屏画面，点击可查看原图。

## 正传 · 玩法与设置

- **地图**支持缩放、拖动和跟随。金色叹号标主线，青色「支」标支线。轻触标记查看交谈、调查或走近提示。默认隐藏足迹，不标出口和宝箱。
- **对话**已建立 76 组普通选择和 32 处限时回应的脚本索引，其中 58 处有好感预览。可在「更多 → 探索辅助」分别关闭下屏作答或好感提示。手柄和上屏仍可使用。
- **队伍**可以查看人物状态、预览装备变化、在自由探索时用药。战斗时下屏显示队伍状态，可切换自动战斗。
- **攻略**收录 48 节离线提示，覆盖主线、迷宫、结局和部分支线。按需打开，可按地点筛选或续读。
- **可选辅助**包括快捷存档、移动速度和战斗倍率。建议先保留独立存档。

## 正传 · 构建前须知

双屏构建入口是 [Duo/Build.ps1](Duo/Build.ps1)。脚本读取玩家自己的游戏目录，在仓库外生成界面图块和剧情索引，并结合上游指定版本的 Android 播放器生成个人安装包。直接用 Unity 打开根项目不会加入双屏功能。

已在 MuMu Android 15 的 960 × 720 虚拟副屏验证部分场景、触控作答及限时回应。尚未在 RP Duo Lite Plus 真机验证手柄焦点、合盖唤醒与长时间运行。自动过场和复杂支线可能缺少标记，地图没有标记不代表剧情已完成。

## 致谢与许可

感谢 [Pal3.Unity](https://github.com/0x7c13/Pal3.Unity) 的作者和贡献者，以及 [RP Duo 开发笔记](https://github.com/zjz1012/rp-duo-dev-notes) 的经验分享。代码沿用上游 [GPL-3.0](LICENSE)。游戏名称、美术、音视频、剧情等内容归各自权利人所有。截图仅展示功能，游戏素材不随代码许可授权。请勿上传个人整合包、游戏文件、存档或签名密钥。
