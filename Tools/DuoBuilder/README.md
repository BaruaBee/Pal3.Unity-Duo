# Windows 双屏打包工具

面向玩家的操作步骤见 [使用说明](使用说明.txt)。工具包运行时需要 Windows x64 和 .NET Framework 4.8。
每次构建只处理一作。密钥使用 PKCS#12，APK 使用 RSA-3072 / SHA-256 和 Android APK 签名方案 v2。
签名格式见 [Android 文档](https://source.android.com/docs/security/features/apksigning/v2)。

## 重建工具包

使用独立开发目录以及 Windows Python 3.12 x64（带 Tk），安装本目录 requirements.txt。
需要 VS 2022 Build Tools 的 Roslyn csc.exe 和 .NET Framework 引用程序集。
在完整仓库的根目录按 Duo 和 PAL3A 下的说明分别构建，保留两份已验证的构建目录。
源码包中的 Source 是本版对应的双屏代码和工具代码，可覆盖到 Pal3.Unity v0.88 的相同相对路径。
原版游戏、官方播放器和任何私钥都不应进入版本控制。

以下 PowerShell 示例中的环境变量分别指向游戏目录、两个私有构建目录和 Roslyn 编译器。
工作目录必须全新，位于仓库和游戏之外。

~~~powershell
$w = 'D:\Build\Duo-1.1'
$t = 'Tools\DuoBuilder'
python "$t\stage.py" --stage "$w\runtime" --pal3 "$env:PAL3" --pal3a "$env:PAL3A" --build3 "$env:BUILD3" --build3a "$env:BUILD3A" --csc "$env:CSC"
python -m PyInstaller --onedir --windowed --noupx --name Pal3DuoBuilder --paths $w --specpath $w --workpath "$w\freeze" --distpath "$w\dist" --hidden-import encodings.gbk "$t\app.py"
Copy-Item -LiteralPath "$w\runtime" -Destination "$w\dist\Pal3DuoBuilder\_internal\runtime" -Recurse
python "$t\release.py" $w "$w\Pal3DuoBuilder-v1.1-beta-win64.zip"
~~~

stage.py 只收集两份 ARM64 扩展、DEX、打包脚本、字库、指令定义和文件校验清单等白名单项目。
从 Art.ps1 复用 CPK 读取代码，和 Atlas.cs、MiniLzo.cs 一起构建两个独立辅助程序。
sealed.py 固定这批文件的摘要，运行前核验。更换游戏版本、脚本或模块后必须重新生成，禁止绕过校验。
release.py 需要本机 Git for Windows 所带的 GPLv2 文本，或通过 GPL2_FILE 指定该文件。

## 验收

在全新目录解压 ZIP。运行 Pal3DuoBuilder.exe --self-test 检查窗口控件和两套运行文件。
命令行构建用 --edition PAL3 或 PAL3A，--game 指向 Steam 根目录，--output 指向输出目录。
可选 --player 指向上游 ZIP 或 APK，--keys 指向旧签名目录。退出码 0 为成功，1 为失败。
使用独立输出目录和 Android SDK Build Tools 36 检查两个产物。

~~~powershell
apksigner verify --verbose --print-certs "$apk"
zipalign -c -P 16 4 "$apk"
python Duo/verify.py "$apk" "$env:PAL3"
# 问情篇请改为 PAL3A/verify.py 与对应的 APK 和游戏目录
~~~

检查错误版本、无效离线包、原版目录内输出、取消、同名目标及签名复用。
对外仅提供工具 ZIP 和校验值，避免分发测试 APK、私钥、剧情文本与图集。
