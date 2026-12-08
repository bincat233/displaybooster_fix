# DisplayBooster SetFps

给 `disp_panel_conf` 的 `PanelMode` 补 `set_fps`，让游戏增强器的 120Hz 能生效。

**面向 Sun_Dream 的 Xperia 1 V Android 17 移植包。** 别的包刷了不一定对得上，装了没效果就卸掉。

在那个包上，游戏增强器里设 120Hz 不生效，logcat 只有一句 `Not found mode with OverwriteRate=120`。原因和排查过程在 [NOTES.md](NOTES.md)。

## 怎么修的

LSPosed 模块，跑在 `com.sonymobile.displaybooster` 自己的进程里，hook 掉 `PanelConfigParser.parse(Context, int)`。不改系统文件，不涉及签名。

先放原解析跑完，再读一遍同一个 XML 把 `set_fps` 收一遍，按索引对到 `PanelConfig.modes` 上，只补那些还是 `-1` 的。`set_fps` 是 `public final int`，用 `sun.misc.Unsafe` 写，拿不到就回退 `jdk.internal.misc.Unsafe`。

只补 `-1`，所以哪天 overlay 把 `set_fps` 补上了，模块自己就什么都不做了。

## 编译

签名密钥不在仓库里。先生成一把，放仓库外，路径随意：

```bash
keytool -genkeypair -keystore ~/.android-keys/displaybooster-fix.keystore -alias k \
  -keyalg RSA -keysize 4096 -validity 10000 -dname CN=DisplayBoosterSetFps
```

然后传口令编译：

```bash
export KS_PASS='<你设的口令>'
./build.sh
```

`build.sh` 默认找 `~/.android-keys/displaybooster-fix.keystore`。要换路径就 `export KS=<路径>`。

需要 JDK 17+ 和 Android SDK（`android.jar` 37+，build-tools 里要有 `aapt2`/`d8`/`apksigner`/`zipalign`）。路径不一样就设 `ANDROID_JAR` 和 `BUILD_TOOLS`。成品在 `out/DisplayBoosterSetFps.apk`。

可选环境变量：`KS`（密钥路径）、`KS_ALIAS`（默认 `k`）、`KS_KEY_PASS`（和库口令不同时用）。口令通过 `env:` 传给 `apksigner`，不会出现在 `ps` 里。

## 装

```bash
adb install -r out/DisplayBoosterSetFps.apk
adb shell su -c 'lspctl module enable --user 0 com.sonymobile.displaybooster.hook'
adb shell su -c 'lspctl scope set --user 0 com.sonymobile.displaybooster.hook com.sonymobile.displaybooster'
```

或者直接在 LSPosed 管理器里开，作用域只有一个 `com.sonymobile.displaybooster`。

**装完必须重启。** DisplayBooster 是开机就在跑的常驻进程，`am force-stop` 弄不掉，只有冷启动才会注入。

## 验证

```bash
# 1. 开机后看补值日志，第 3 位应该从 -1 变成 120
adb shell su -c "logcat -d | grep -E 'DispBoosterSetFps|PanelConfig:panel_mode'"

# 2. 给个应用设 120Hz，或启动一个已经设了 120Hz 的游戏
adb shell su -c "logcat -d | grep -E 'DisplayBooster: .*(Change to|Not found mode)'"

# 3. 看实际刷新率
adb shell su -c "dumpsys display | grep mActiveSfDisplayMode"
```

## 不想要了

```bash
adb uninstall com.sonymobile.displaybooster.hook
```

重启就回到原来的行为。模块不碰系统文件，卸了就是完全复原。

## 仓库里有什么

```
AndroidManifest.xml             模块 APK 的清单（简介走 android:description）
res/values/strings.xml          简介文本
META-INF/xposed/java_init.list  入口类
META-INF/xposed/module.prop     模块属性（minApiVersion/targetApiVersion = 102）
META-INF/xposed/scope.list      作用域
src/…/hook/SetFpsHook.java      hook 实现
stubs/…                         libxposed API 的编译期占位，不进 APK
build.sh                        编译 + 打包 + 签名
NOTES.md                        排查记录
```

签名密钥、构建产物、以及排查时反编译目标应用产生的文件都不在仓库里，见 `.gitignore`。
