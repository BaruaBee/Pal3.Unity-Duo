# Windows 双屏打包工具

**方块版《问情篇》尚未实测。** 本版兼容模式尚待真实安装目录验证。

面向玩家的操作步骤见 [使用说明](使用说明.txt)。工具包运行时需要 Windows x64 和 .NET Framework 4.8。
每次构建只处理一作。密钥使用 PKCS#12，APK 使用 RSA-3072 / SHA-256 和 Android APK 签名方案 v2。
签名格式见 [Android 文档](https://source.android.com/docs/security/features/apksigning/v2)。

## 重建工具包

使用独立开发目录以及 Windows Python 3.12 x64（带 Tk），安装本目录 requirements.txt。
需要 VS 2022 Build Tools 的 Roslyn csc.exe 和 .NET Framework 引用程序集。
在完整仓库的根目录按 Duo 和 PAL3A 下的说明分别构建，保留两份已验证的构建目录。
源码包中的 Source 是本版对应的双屏代码和工具代码，可覆盖到 Pal3.Unity v0.99.3 的相同相对路径。
原版游戏、官方播放器和任何私钥都不应进入版本控制。

以下示例用 PAL3、PAL3A 指向 Steam 目录，CUBE3 指向方块单机版正传，BUILD3、BUILD3A 指向私有构建目录，CSC 指向 Roslyn 编译器。构建目录需保留与 libduo.so 同次生成的 side.inc，以及问情篇的 symbols.inc。工具仅收集其摘要。
有方块问情篇原版时可追加 `--cube3a "$env:CUBE3A"` 建立严格的校验清单。两作都可省略方块目录，缺少本作方块清单时才启用结构兼容检查。
工作目录必须全新，位于仓库和游戏之外。

~~~powershell
$w = 'D:\Build\Duo-1.8.1'
$t = 'Tools\DuoBuilder'
python "$t\stage.py" --stage "$w\runtime" --pal3 "$env:PAL3" --pal3a "$env:PAL3A" --cube3 "$env:CUBE3" --build3 "$env:BUILD3" --build3a "$env:BUILD3A" --csc "$env:CSC"
python -m PyInstaller --onedir --windowed --noupx --name Pal3DuoBuilder --paths $w --specpath $w --workpath "$w\freeze" --distpath "$w\dist" --hidden-import encodings.gbk "$t\app.py"
Copy-Item -LiteralPath "$w\runtime" -Destination "$w\dist\Pal3DuoBuilder\_internal\runtime" -Recurse
python "$t\release.py" $w "$w\Pal3DuoBuilder-v1.8.1-beta-win64.zip"
~~~

stage.py 只收集两份 ARM64 扩展、DEX、打包脚本、字库、指令定义和文件校验清单等白名单项目。
从 Art.ps1 复用 CPK 读取代码，和 Atlas.cs、MiniLzo.cs 一起构建两个独立辅助程序。
sealed.py 固定这批文件的摘要，运行前核验。更换游戏版本、脚本或模块后必须重新生成，禁止绕过校验。
release.py 需要本机 Git for Windows 所带的 GPLv2 文本，或通过 GPL2_FILE 指定该文件。
若本地 Python 的 ssl 模块附带证书排除清单（如同目录的 codex-rejected-cas.pem），请把它复制到 `_internal` 后再打包。否则冻结版 HTTPS 下载会找不到该文件。该文件是公开证书数据，已单独列入 release.py 白名单。

## 验收

可在 Visual Studio 开发者命令行使用 cl /EHsc /std:c++17 Tools\DuoBuilder\test_tempo.cpp 编译并运行 test_tempo.exe，检查全局速度、战斗覆盖、暂停与恢复。该测试使用模拟时钟，另需在游戏中验证战斗。

在全新目录解压 ZIP。运行 Pal3DuoBuilder.exe --self-test 检查窗口控件和两套运行文件。
命令行构建用 --game 指向 Steam 或方块游戏根目录，--output 指向输出目录。可省略 --edition 自动识别作品。指定 PAL3 或 PAL3A 时，目录与所选作品不符会报错。
运行 python Tools/DuoBuilder/test_resources.py 检查已知清单、兼容模式、错选作品、缺失文件和损坏资源。
已知清单逐文件比对，不匹配时不会退回兼容模式。未建方块清单时，需有方块平台文件或符合高采样率音效及不同音乐包的特征。按 Steam 清单的文件名核对 CPK 内部路径索引和音效结构，再按本地原始字节生成安装清单。结构校验无法验证未知发行版的全部内容。
可选 --player 指向上游 ZIP 或 APK，--keys 指向旧签名目录。退出码 0 为成功，1 为失败。
使用独立输出目录和 Android SDK Build Tools 36 检查两个产物。

~~~powershell
apksigner verify --verbose --print-certs "$apk"
zipalign -c -P 16 4 "$apk"
python Duo/verify.py "$apk" "$env:PAL3"
# 问情篇请改为 PAL3A/verify.py 与对应的 APK 和游戏目录
~~~

检查错误版本、无效离线包、原版目录内输出、取消、同名目标及签名复用。
工具 ZIP 只发布打包工具、源码、说明和许可。Release 另附两作的 ARM64 数据导入版。发布前分别运行 `python Duo/verify.py "$apk" --no-data` 和 `python PAL3A/verify.py "$apk" --no-data`，核验签名和对齐后生成 SHA-256 清单。不要上传个人整合包、原版游戏目录、存档或私钥。

## 仙术熟练度回归测试

在 Visual Studio 开发者命令提示符中，从临时构建目录运行以下命令。将 %SRC% 指向仓库根目录。两次测试分别覆盖正传和问情篇的计数上限，并检查快照刷新、连续施法、队员隔离和重新开启倍率。

~~~bat
cl /nologo /EHsc /std:c++17 "%SRC%\Tools\DuoBuilder\test_skill.cpp" /Fe:skill3.exe && skill3.exe
cl /nologo /EHsc /std:c++17 /DDUO_PAL3A "%SRC%\Tools\DuoBuilder\test_skill.cpp" /Fe:skill3a.exe && skill3a.exe
~~~

## 下屏辅助回归测试

同样在临时构建目录中分别编译以下两个程序。它们用模拟接口运行两作共用的 FieldAssist.h，覆盖开关切换、道具计时、步行和跑步、剧情速度、队员切换、药品库存与金钱上限。

~~~bat
cl /nologo /EHsc /std:c++17 /utf-8 "%SRC%\Tools\DuoBuilder\test_field.cpp" /Fe:field3.exe && field3.exe
cl /nologo /EHsc /std:c++17 /utf-8 /DDUO_PAL3A "%SRC%\Tools\DuoBuilder\test_field.cpp" /Fe:field3a.exe && field3a.exe
~~~

## 对话回归测试

在源码仓库根目录用 JDK 编译并读取两份待测 APK。测试覆盖位置偏移、选项重排、重复文字、预览开关和特殊剧情索引。

~~~powershell
javac -encoding UTF-8 -d "$w/check" DuoShared/DialogueHints.java Tools/DuoBuilder/TestDialogueHints.java
java -cp "$w/check" duo.TestDialogueHints "$env:APK3" "$env:APK3A"
~~~
