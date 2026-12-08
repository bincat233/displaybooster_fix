# 排查记录

这份只记排查过程。用不上的话不用看。

## 设备

XQ-DQ72（pdx234，Xperia 1 V），系统指纹 `Sony/XQ-GE74/XQ-GE:17/73.1.A.2.100/...`，即 1 VII 的 system 跑在 1 V 上。

## 实测到的

全部能指到设备上的文件或命令输出：

| 项 | 值 |
|---|---|
| `/system_ext/priv-app/DisplayBooster/DisplayBooster.apk` | `versionName=1.1`，`minSdk=37`，`persistent=true` |
| `/product/overlay/DisplayBooster-Pdx234.apk` | `versionName=1.0`，17111 B，`com.sonymobile.displaybooster.pdx234` |
| 后者的清单 | `isStatic=true`，`priority=275`，`targetPackage=com.sonymobile.displaybooster` |
| 前者 `res/xml/disp_panel_conf.xml` | 空壳，只有 `<Config type="panel" version="1.0"/>` |
| 后者 `res/xml/disp_panel_conf.xml` | 8 个 `<Mode>`，属性是 `fps_mode/label/frameskip/max_fps/min_fps/hmd/overdrive/vrr`，无一带 `set_fps` |
| 后者的 `<Config>` | `version="2.0"`，但属性集仍是旧的 |
| `/product` 挂载 | `ro,seclabel,relatime,discard` |
| `/product/overlay/` 里的 overlay 数 | 125 |
| logcat | `DisplayBooster: Not found mode with OverwriteRate=120` |

## 怎么推的

`PanelMode.set_fps` 读到缺失属性取 `-1` → 8 个实例全是 `-1` → `getModeBySetFps(120)` 里 `-1 >= 120` 恒假 → 返回 null → 120Hz 请求被静默丢弃。

## 没查实的

- **这份 overlay 为什么还是旧的**：没翻移植包的修改记录，不知道是谁、什么时候、出于什么原因留下的。可能是移植时漏掉，也可能是别的途径带进来的。
- **`/product` 上的 APK 验签策略**：我说过可能走 `bootstrap` 验签（只校包名和文件摘要，不校验证书链），**没验证**，也没为了验证去动系统盘。实际那份 overlay 带的是 Sony 正式 Live 签名。
- **8 个 `<Mode>` 各自该填什么 `set_fps`**：没有 1 VII 原厂那份可对照。代码里按 `fps_mode` 推（100/1/2/3 → 60，101/4/5/6 → 120，不认识则回退 `max_fps`）是权宜，不是标准答案。
- **模块是否真的注入生效**：当前 logcat 缓冲区里没有 `DispBoosterSetFps` 的补值日志，也没复现 `Not found mode`。要冷启动一次抓 logcat 才能确定。

## 另一条路

给 `/product/overlay/DisplayBooster-Pdx234.apk` 里的 `disp_panel_conf.xml` 补上 `set_fps`。障碍是 `/product` 只读（要重打镜像），以及上面那条“不知道该填什么值”。
