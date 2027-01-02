# 仙剑三外传 · 问情篇 · 双屏 / RP Duo Lite Plus 测试版 17

双屏打包工具 v1.8.1 Beta 可自动识别 Steam 和方块单机版目录。**方块版《问情篇》尚未实测。** 方块版兼容模式仍需原版目录验证。

[玩家使用说明](../Tools/DuoBuilder/使用说明.txt)包含离线打包和旧签名复用步骤。下文为源码构建说明。

基于 [Pal3.Unity v0.99.3](https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.99.3) 的 Android ARM64 本地适配。独立应用 ID 为 `org.rpduo.pal3ax`。上层 Unity 工程同步了显示文案修改。双屏功能通过本目录的构建入口打包。

永安当捉鬼使用独立布防图，支持地图选点、布置机关、拆除退款和使用道具。剧情表情回应仍使用原有的选项页。探索地图可[切换固定朝向或跟随镜头](../README.md#探索地图朝向)。详见[小游戏下屏操作](../README.md#小游戏下屏操作)。构建时保留同级的 `DuoShared/`。修改 `MiniPanel.h` 后请重新编译原生库。

本版从运行信息和简繁体彩蛋对话中移除了加群及关注邀请，启动页保留复刻版作者署名。在「游戏设置 → 游戏 → 运行信息显示」选择「关闭」可隐藏整行。使用预编译播放器时，pack.py 在本地更新启动提示、运行信息、首页和简繁体对话显示文本，保留字符串编号和其余资源。首次升级请勿使用 -ReuseData。

[返回两作首页](../README.md) · [本地构建](#本地构建) · [双屏实测](#双屏实测) · [功能与验证范围](#功能与验证范围)

[下屏七项新功能](../README.md#下屏七项新功能)涵盖地图标记、换领队、仙术、商店、尸块、合击和对白。两作共用 `DuoShared/Companion.h` 与 `DuoShared/Companion.java`。更新原生头文件后请重新编译原生库。

## 获取源码

已下载正传双屏版最新源码的用户可以跳过本步。

```sh
git clone --single-branch --branch rp-duo https://github.com/BaruaBee/Pal3.Unity-Duo.git Pal3Duo
cd Pal3Duo
```

## 准备文件

1. 使用本工程的 `rp-duo` 分支，保留完整目录。下面的命令从项目根目录执行。请使用 Windows 和 PowerShell 7.6，安装 Python 3.9 以上版本、JDK 21、Android 平台 36、Build Tools 36.0.0 与 NDK r27d。将 `JAVA_HOME` 和 `ANDROID_HOME` 指向相应安装目录。
2. 从 [上游 v0.99.3 发布页](https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.99.3) 取得 `PAL3A_v0.99.3_Android.zip`，解压出 `PAL3A_v0.99.3_Android.apk`。请选问情篇，播放器与本篇不通用。播放器 APK 的 SHA-256 应为 `b5dae2031778a93ad79b6cca65c9024343141102b49c9daab707c77f5a44717f`。
3. 在本机准备已安装的 Steam 版《仙剑奇侠传三外传·问情篇》，目录下应有 `basedata`、`scene`、`movie`、`music` 和 `snd`。原始游戏目录只读，构建目录和 APK 输出都请放在仓库及游戏目录之外。预留至少 10 GB 临时空间。

**升级提示**　v0.99.3 支持 v2 至 v6 存档。记录角色徘徊中心时可能写出 v5，记录图鉴或迷宫探索等信息时可能写出 v6。v0.97 最多支持 v4，回退时请使用升级前的备份。

## 本地构建

将示例路径替换为本机路径。脚本使用本机 Android 工具链与 Python 标准库。请在本机执行，不要把游戏资源传到公共 CI。

```powershell
$game = 'E:/Games/PAL3A'
$player = 'E:/LocalBuild/PAL3A_v0.99.3_Android.apk'
$build = 'E:/LocalBuild/duo-pal3a'
$apk = 'E:/LocalBuild/PAL3A-Duo-v17-arm64.apk'
$sdk = $env:ANDROID_HOME

./PAL3A/Build.ps1 `
    -Player $player `
    -GameFiles $game `
    -AndroidJar "$sdk/platforms/android-36/android.jar" `
    -BuildTools "$sdk/build-tools/36.0.0" `
    -NdkBin "$sdk/ndk/27.3.13750724/toolchains/llvm/prebuilt/windows-x86_64/bin" `
    -Build $build `
    -Output $apk

python ./PAL3A/verify.py $apk $game
```

构建脚本会签名并检查 APK 对齐。验证脚本按本次测试使用的 Steam 数据版本校验 494 个资源文件、39 张菜单与表情图片、剧情索引与运行接口。其他数据版本可能无法通过，勿跳过校验强行安装。

## 安装与使用

1. 本地 APK 包含自备游戏数据，仅供本人使用。将签名 APK 复制到掌机，建议预留 7 GB 可用空间。打开两块屏幕，从上屏启动，允许首次解包完成后再点「进入游戏」。
2. 下屏未出现时，在启动页点授权提示，允许本应用显示在其他应用上层，再重新进入。未授权会尝试使用系统副屏。游戏主窗口负责接收原有的手柄输入。
3. 下屏地图支持双指缩放、拖动和归位。金色叹号为主线，青色「支」为支线。提示只覆盖当前层已激活且能匹配的事件。不会把普通出口、宝箱或拾取物标成路线。
4. 「更多 → 探索辅助」可分别关闭好感预览和下屏作答。轻触一行或一个表情后松手即可提交，滑出再松开可取消。找不到匹配时，请用上屏或手柄作答。好感度页面显示引擎总值，包含两位角色各自初始的 20 点。该页还可切换游戏自身的「迷宫随时存档」并使用「检查并脱困」，点「展开说明」查看限制。
5. 「更多 → 攻略卷宗」支持按地点筛选和续读，可能涉及剧透。「逆天改命」里的金钱、恢复全队和添加物品会先试存空白槽。跳过 0 号自动档与 98 号通关档。没有空槽会取消操作。仍建议自留正常进度，战斗倍率和资源辅助可能影响剧情战。
6. 长按下屏底栏约一秒保存下屏截图。存档位于应用外部目录 `Android/data/org.rpduo.pal3ax/files/Saves/PAL3A/`，与本篇及 PC 版隔离。卸载前备份存档。保留本地构建目录中的 `local.p12` 和 `key.pass` 以便签署更新，勿对外分享。

## 双屏实测

| 唐家堡 · 点选主线触发点 | 蜀山 · 预览两位同伴的好感变化 |
| :---: | :---: |
| [![上屏探索，下屏提示走近道士](Screenshots/duo-explore.png)](Screenshots/duo-explore.png) | [![上屏显示文字选项，下屏可直接作答](Screenshots/duo-choice.png)](Screenshots/duo-choice.png) |

[![母慈子孝支线的上下屏表情与好感提示](Screenshots/duo-symbol.png)](Screenshots/duo-symbol.png)

在 Android 15 模拟器上使用测试存档分别截取同场景上屏（1280 × 720）和虚拟下屏（960 × 720），按原比例上下排列。表情场景来自调试构建。点击图片可放大查看。

## 下屏细节

| 人物 · 装备与属性 | 行囊 · 分类与数量 |
| :---: | :---: |
| ![南宫煌](Screenshots/hero.png) | ![行囊](Screenshots/bag.png) |
| **地图 · 只显示任务点** | **攻略卷宗 · 地点筛选与续读** |
| ![唐家堡地图](Screenshots/map.png) | ![章节索引](Screenshots/guide.png) |
| **文字选择** | **表情回应** |
| ![文字选择](Screenshots/dialogue.png) | ![表情回应](Screenshots/symbol.png) |
| **支线 · 母慈子孝** | **逆天改命 · 可选辅助** |
| ![支线位置与触发方式](Screenshots/side.png) | ![可选的探索和战斗辅助](Screenshots/assist.png) |

## 功能与验证范围

- 地图按当前层显示可行走区域与角色朝向。收录 110 条主线条件和 53 条支线规则。标记受队伍、故事阶段及实体是否激活影响，自动过场或复杂分支可能没有标记。
- 本地索引包含 28 组文字选项和 12 处表情回应，分别有 3 组和 8 处含直接好感变化。普通教学对话最多 10 项，超过 6 项时分两列显示。
- 离线卷宗 38 节，含主线、迷宫、部分支线与结局。辅助功能包括快速存档、移动速度、物品、资源和战斗倍率。建议保留独立的正常进度。
- 模拟器抽测了开局、读写存档、地图、行囊、人物、攻略和两种下屏选择。未逐条验证所有任务和战斗辅助，尚未在 RP Duo Lite Plus 实机验证手柄焦点、合盖唤醒和长时间运行。

## 适配说明

- 基于上游 PAL3A v0.99.3。应用版本名 0.99.3.17，versionCode 99017。构建目录需和本篇分开。更换播放器或游戏数据后完整构建，更新支线或表情规则后重新编译原生库。
- Art.ps1 与 Atlas.cs 读取本机 UIArtist.plug、TGA 图集以及 7 张表情。pack.py 只收录指定目录的 CPK、snd 下的 WAV 和运行资源，不读 PC 存档。场景和声音等文件压缩存放，首次解包按 SHA-256 校验。
- events.py 和 choices.py 解析 scene/sce.cpk 的 1,928 段脚本。主线收录 103 个脚本的 110 条阶段检查。支线收录 53 条判定，考虑队伍、物品、金钱和阶段。场景文件中有 83 个主线脚本、52 个支线脚本可找到直接引用。引用可能是未激活实体，脚本也会动态改绑，数字不代表任务总数。
- 普通选项采用指令 65，表情采用 185。构建时按脚本、指令位置和左右顺序索引，分别按 0 起始和 1 起始跟踪分支。只展示直接好感增量，不推断后续任务奖励。自动剧情、从地图上先唤醒哪位同伴等没有点击框的情况，参见攻略。
- Game.java 挂载副屏。Panel.java 负责触控和绘制。bridge.cpp 在 Unity 主线程读取队伍、背包、战斗和地形信息。提交前检查当次选择的编号、数量和当前等待对象，避免过期触摸误选。升级上游播放器需重新验证这些字段与方法。

## 资料与许可

行程、角色和好感变化以玩家自备的 Steam 版脚本、场景文件及本仓库的 PAL3A 命令为基础。路线和支线提示参考 [Steam 玩家通关笔记](https://steamcommunity.com/sharedfiles/filedetails/?id=2524094451) 与 [流程攻略](https://www.bilibili.com/opus/1020289671835418664)，按下屏篇幅另行编写。章节是简明提示，未逐条实机通关。双屏窗口处理参考 [RP Duo 开发笔记](https://github.com/zjz1012/rp-duo-dev-notes)。

代码许可见 [GPL-3.0](../LICENSE)。游戏和截图中的原作内容归各自权利人所有。请勿发布整合包、解出的图块或剧情脚本。

## 数据导入版与下屏验证

使用全新构建目录，给 Build.ps1 增加 -NoData，不复用内置数据版的 base.apk。开发机仍需自备原版目录以生成双屏界面与选择索引。使用 `python PAL3A/verify.py "$apk" --no-data` 检查。下屏「更多」可查看自动存档历史。「探索辅助」里可分别打开物品与宝箱标记。两种安装包的存档和签名要求相同。

## 对话兼容性

下屏的「更多 → 探索辅助 → 展开说明」显示当前会话的最近一条提示记录。精确定位失败时，普通选项必须整组文字和顺序唯一匹配。限时回应与表情还需限定场景和脚本。对话中的特殊好感分支只作提示，不提供额外操作。测试命令见 [打包工具开发说明](../Tools/DuoBuilder/README.md)。
