# 仙剑三 · 双屏 / RP Duo Lite Plus 测试版 21

双屏打包工具 v1.8.1 Beta 可自动识别 Steam 和方块单机版目录。正传已建立 Steam 和方块单机版两套哈希清单。[玩家使用说明](../Tools/DuoBuilder/使用说明.txt)包含离线打包和旧签名复用步骤。下文为源码构建说明。

基于 [Pal3.Unity v0.99.3](https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.99.3) 的 Android ARM64 本地适配。独立应用 ID 为 `org.rpduo.pal3x`。上层 Unity 工程同步了显示文案修改。双屏功能通过本目录的构建入口打包。

古董鉴定、打苍蝇、冰风谷滑雪和行船支持下屏操作。滑雪全程使用独立雪道图。探索地图可[切换固定朝向或跟随镜头](../README.md#探索地图朝向)。详见[小游戏下屏操作](../README.md#小游戏下屏操作)。构建时保留同级的 `DuoShared/`。修改 `MiniPanel.h` 后请重新编译原生库。

本版从运行信息和简繁体彩蛋对话中移除了加群及关注邀请，启动页保留复刻版作者署名。在「游戏设置 → 游戏 → 运行信息显示」选择「关闭」可隐藏整行。使用预编译播放器时，pack.py 在本地更新启动提示、运行信息、首页和简繁体对话显示文本，保留字符串编号和其余资源。首次升级请勿使用 -ReuseData。

[返回两作首页](../README.md) · [问情篇构建与安装](../PAL3A/README.md)

[下屏七项新功能](../README.md#下屏七项新功能)涵盖地图标记、换领队、仙术、商店、尸块、合击和对白。两作共用 `DuoShared/Companion.h` 与 `DuoShared/Companion.java`。更新原生头文件后请重新编译原生库。

## 获取源码

```sh
git clone --single-branch --branch rp-duo https://github.com/BaruaBee/Pal3.Unity-Duo.git Pal3Duo
cd Pal3Duo
```

## 准备文件

1. 获取本 fork 的 `rp-duo` 分支，保留完整目录。下面的命令从项目根目录执行。请使用 Windows 和 PowerShell 7.6，安装 Python 3.9 以上版本、JDK 21、Android 平台 36、Build Tools 36.0.0 与 NDK r27d。将 `JAVA_HOME` 和 `ANDROID_HOME` 指向相应安装目录。
2. 从 [上游 v0.99.3 发布页](https://github.com/0x7c13/Pal3.Unity/releases/tag/v0.99.3) 取得 `PAL3_v0.99.3_Android.zip`，解压出 `PAL3_v0.99.3_Android.apk`。请选择本篇，勿用 PAL3A 或其他版本。播放器 APK 的 SHA-256 应为 `fb923e42c92e41e5ca5a6f7750ebd693b64829ff91296658b5870862cc54f236`。
3. 在本机准备已安装的 Steam 版或方块单机版《仙剑奇侠传三》，目录下应有 `basedata`、`scene`、`movie`、`music` 和 `snd`。原始游戏目录只读，构建目录和 APK 输出都请放在仓库及游戏目录之外。预留至少 10 GB 临时空间。

**升级提示**　v0.99.3 支持 v2 至 v6 存档。记录角色徘徊中心时可能写出 v5，记录图鉴或迷宫探索等信息时可能写出 v6。v0.97 最多支持 v4，回退时请使用升级前的备份。

## 本地构建

将示例路径替换为本机路径。脚本使用本机 Android 工具链与 Python 标准库。请在本机执行，不要把游戏资源传到公共 CI。

```powershell
$game = 'E:/Games/PAL3'
$player = 'E:/LocalBuild/PAL3_v0.99.3_Android.apk'
$build = 'E:/LocalBuild/duo'
$apk = 'E:/LocalBuild/PAL3-Duo-v21-arm64.apk'
$sdk = $env:ANDROID_HOME

./Duo/Build.ps1 `
    -Player $player `
    -GameFiles $game `
    -AndroidJar "$sdk/platforms/android-36/android.jar" `
    -BuildTools "$sdk/build-tools/36.0.0" `
    -NdkBin "$sdk/ndk/27.3.13750724/toolchains/llvm/prebuilt/windows-x86_64/bin" `
    -Build $build `
    -Output $apk

python ./Duo/verify.py $apk $game
```

构建脚本会签名并检查 APK 对齐。验证脚本按所选游戏目录校验 354 个资源文件、34 张菜单图片、剧情索引与运行接口。其他数据版本可能无法通过，勿跳过校验强行安装。

## 安装与使用

- **本地输出的 APK 含玩家自己的游戏数据，仅供个人使用，请勿发布。** 构建目录内还含提取的图块、场景脚本、临时 APK、`local.p12` 和 `key.pass`，请不要分享。保管好密钥和密码，签名不一致时无法覆盖安装。卸载前请先导出存档。
- 将签名 APK 复制到掌机，建议预留 6 GB 空间。打开两块屏幕，从上屏启动，等待首次校验和解包完成后进入游戏。优先尝试系统副屏。若下屏仍显示桌面，可在启动页授权本应用「显示在其他应用的上层」后重启。
- 在「更多 → 探索辅助」分别设置主线、支线、对话好感和下屏作答。轻触一行立即提交，滑出再松开可取消。点「等到超时」锁定下屏回应，再点可解除锁定。计时照常进行，手柄和上屏仍能作答。未识别时请通过上屏或手柄选择。该页还可切换游戏自身的「迷宫随时存档」并使用「检查并脱困」，点「展开说明」查看限制。
- 长按下屏底栏约一秒保存当前下屏截图。图片位于应用外部文件目录的 `DuoScreens` 中。

测试版 21 的版本号为 0.99.3.21，versionCode 为 99021。播放器、应用版本或原版数据变化后应重新生成 base.apk。修改原生代码或支线规则后应重新编译 libduo.so。默认完整构建即可，复用时请留意这两项限制。

## 设计

- Start.java 和 InstalledData.java 负责解包和检查用户提供的资源。资源保存在应用外部专用目录，清单摘要保存在应用私有目录。与桌面原版、上游 APK 的数据互相隔离。
- Game.java 将显示与生命周期绑定。优先使用已经授权的副屏悬浮窗，保持手柄焦点在主屏。未授权时尝试 Android Presentation。仅在前台显示。窗口处理参考 [同型号实测笔记](https://github.com/zjz1012/rp-duo-dev-notes)。
- Art.ps1 从用户的 basedata.cpk 只读解包菜单图集和 ui_opt.tli 索引表。Atlas.cs 还原 TGA 与 DXT3 纹理，导出 34 张原版菜单图片到构建目录。图块编号针对当前 Steam 数据版本。pack.py 另将工程自带的霞鹜文楷嵌入 duoskin。编译时需要 PowerShell 的 System.Drawing 支持。
- Art.ps1 只读提取本地 SCE 到构建目录。events.py 匹配主线变量 0x8000 的相等比较与写入，并单列部分未直接写入主线变量的对话。events.tsv 只记录地区、脚本号和阶段值。它不解析完整分支控制流，也不表示每个脚本都能在地图找到实体。
- bridge.cpp 读取当前层、主线变量和已激活对象。任务候选仅取自动事件、可调查物、可交谈角色。触发区用矩形中心，物件和人物用所在格。Panel.java 按当前阶段筛选，无匹配不显示。普通门、出口和拾取物没有标注层。
- choices.py 根据上游 PAL3 命令类型读取 SCE 指令，以文件、脚本号、显示指令之后的字节位置作为选项键。对普通选项按索引追踪相等比较、跳转和指令 43。限时选择以回应为 1、超时为 0。单独校对了泪眼问花两次读取同一变量、玄天异果金钱判断与玉蝉出牙环物品分支。构建时生成 choices.tsv 和 side.inc。更新游戏数据或改变脚本时，需要重新核查分支和测试。
- side.inc 在原生模块编译时加入，匹配 44 处脚本规则。39 处在 SCN 有直接的角色或物件引用，部分其余脚本由运行时改绑或被其他脚本调用。仅当前层存在已激活实体时可以定位。多个区域共用脚本时取离玩家最近的区域中心。重建规则时不要使用 -ReuseNative。
- bridge.cpp 在对话进行时读取 _selectionOwner 或 _activeDialogue、脚本位置和选项数量。由 Panel.java 匹配 76 组普通选择和 32 处限时回应，其中 28 组普通选择和 30 处限时回应带好感信息。N 和 W 表示不含好感预览的普通选择和限时回应，空列必须保留。
- 下屏触摸请求携带本次对话编号、选项下标和选项数量。在 UnityMain 线程重新检查对话标识，普通选择使用 UI Toolkit 的 CanAcceptChoiceInput 和 CommitChoice，由游戏恢复状态并解开脚本等待。限时回应使用当前对话的跳过请求，若仍在打字则在同一次限时回应内继续确认。等到超时仅锁定下屏回应，计时和手柄继续由游戏处理。失配时不提交。
- guide.tsv 每行依次为地区编号列表、节名、四条短提示。按地区筛选，不推断任务状态。当前章节存入应用的 SharedPreferences。参考资料见下文。
- Panel.java 负责副屏触控、分类、缩放、标记与战斗状态。地图使用当前导航层的可通行网格，原始精细地图和物品模型留在主屏。
- bridge.cpp 在 UnityMain 消息循环中通过 IL2CPP 导出接口读取和调用本应用的托管对象，按游戏状态限制操作。界面线程不持有引擎对象。与 v0.99.3 的类名和字段绑定，升级引擎后需重新检查。
- pack.py 固定校验上游 APK 的 SHA-256，保留 Unity 运行库与原始 DEX，添加本工程的启动页、副屏和原生模块。UnityPlayerActivity.stub 仅编译期使用。新应用由本地生成的独立证书签名。
- 「迷宫随时存档」读取并切换 `GameSettings.AllowMazeSaving`：调用五参数 `TrySaveGlobalSettings` 时保留当前战斗开关、全局速度及 AlwaysEnableJusticeBook 设置，成功后回读状态。「检查并脱困」复用 `ActorMovementController.RecoverStuckPlayer` 并沿用上游要求的自由行动前置检查。快捷存档失败时区分迷宫未开随时存档、无空槽和写入失败。只有 `SaveGameStateToSlot` 成功后才会继续加钱、恢复或添加物品。
- 正传的限时对白下屏提示改用游戏自身的 `DialogueManager.ReactionExpired` 判定。v0.99.3 中正传在 4 秒整仍可作答，问情篇到达 4 秒时关闭。游戏暂停时不再发送跳过请求。

## 攻略资料

地点与通路依据本地 Steam 版场景脚本及复刻工程地点表。迷宫机制参照 [Steam 随附游戏说明书的迷宫指南](https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/1536070/manuals/%E4%BB%99%E5%89%91%E5%A5%87%E4%BE%A0%E4%BC%A0%E4%B8%89_%E6%B8%B8%E6%88%8F%E8%AF%B4%E6%98%8E%E4%B9%A6.pdf?t=1627366653#page=14) 和 [52PK 迷宫走法](https://pal.52pk.com/shtml/20090806/603428.shtml)。行程、支线和分歧参考 [全流程攻略](https://www.bilibili.com/opus/1014723398493798403)、[Steam 玩家通关笔记](https://steamcommunity.com/sharedfiles/filedetails/?id=2487471037) 及 [五结局说明](https://chinesepaladin.fandom.com/zh/wiki/仙劍奇俠傳三?variant=zh-cn)。章节为重新编写的简明操作提示。复刻版与 PC 原版可能存在差异，各条分支未在掌机逐一通关验证。

代码许可见 [GPL-3.0](../LICENSE)。

## 数据导入版与下屏验证

使用全新构建目录，给 Build.ps1 增加 -NoData，不复用内置数据版的 base.apk。开发机仍需自备原版目录以生成双屏界面与选择索引。使用 `python Duo/verify.py "$apk" --no-data` 检查。下屏「更多」可查看自动存档历史。「探索辅助」里可分别打开物品与宝箱标记。两种安装包的存档和签名要求相同。

## 对话兼容性

下屏的「更多 → 探索辅助 → 展开说明」显示当前会话的最近一条提示记录。精确定位失败时，普通选项必须整组文字和顺序唯一匹配。限时回应与表情还需限定场景和脚本。对话中的特殊好感分支只作提示，不提供额外操作。测试命令见 [打包工具开发说明](../Tools/DuoBuilder/README.md)。
