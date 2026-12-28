# sheas-cealerEO (Android)

**代码移植贡献于Eobsyyz**

面向 Android 手机的内置本地代理浏览器，移植自 `cealer-browser-ios`，底层复用升级后的 Go 代理核心（基于 [`SpaceTimee/Sheas-Cealer`](https://github.com/SpaceTimee/Sheas-Cealer)、[`SpaceTimee/Cealing-Host`](https://github.com/SpaceTimee/Cealing-Host) 与 [`xihale/snirect`](https://github.com/xihale/snirect)）。

无需 Root，无需开启 `VpnService`，不占用系统 VPN 槽位，支持自动拉取最新 `Cealing-Host.json` 规则并热更新。

## 主要功能

- **专属启动页**：启动时单独展示「`代码移植贡献于Eobsyyz`」页面并停留 1 秒后平滑进入主界面。
- **规则自动同步**：依次尝试 GitHub Raw → GitLab → jsDelivr 镜像同步最新 `Cealing-Host.json`，支持一键同步与自定义 JSON 规则叠加/域名排除。
- **增强多 IP 故障转移**：针对 `github.com`、`api.github.com`、`codeload.github.com`、`*.githubassets.com`、`*.githubusercontent.com`、`x.com`、`twitter.com`、`t.co`、`*.twimg.com`、`pinterest.com`、`reddit.com`、`*.pximg.net` 等内置多 IP 自动切换。
- **完整的网站登录与注册支持**：
  - 默认开启 Cookie 与第三方 Cookie（登录 OAuth 必需），支持 `DOM Storage`、`IndexedDB`。
  - 自动去除 WebView `; wv` 标识，减少 Google / X / Cloudflare 等登录验证拦截。
  - 支持 `target="_blank"` 与 `window.open` 授权弹窗自动转新标签页、自动关闭回跳。
  - 支持网页文件上传（头像/证件/附件）、JS `alert`/`confirm`/`prompt` 对话框、`DownloadManager` 下载。
  - `network_security_config.xml` 信任系统与用户 CA，配合严格锚点校验（绝不盲目跳过未知证书错误）。
- **浏览记录**：可自定义开关记录，支持按日期分组、关键词搜索、单条删除和一键清空。
- **隐私锁屏**：可选开启后台自动锁定（指纹 / 面容 / 系统锁屏密码），自定义离开超时时间，并支持开启 `FLAG_SECURE` 隐藏多任务缩略图。
- **网络诊断与日志**：内置常见域名一键测试、DNS 探测、核心重启与实时日志复制/清空。

## 手机安装与登录必读（CA 证书信任）

1. 前往 GitHub Releases 下载最新 APK（现代手机推荐 `arm64`，不确定机型选 `universal`）。
2. 在手机上安装并打开 **`sheas-cealerEO`**。
3. 进入「**设置 → 证书**」：
   - 点击「**一键安装 CA 证书到系统**」，按系统提示选择「CA 证书」并确认；
   - 若部分国产 ROM 拦截一键安装，点击「**导出 `sheas-cealerEO-CA.crt` 到下载目录**」，然后手动前往：
     `设置 → 安全与隐私 → 更多安全设置 → 加密与凭据 → 安装证书 → CA 证书`，选择该文件完成安装。
4. 返回应用点击刷新，看到绿色「**已检测到系统信任本地 CA**」即完成配置。

## 上游 Pixiv 规则说明

上游 `SpaceTimee/Cealing-Host` 已在 `1.1.4.55`（Issue #60）中移除 `*.pixiv.net` 与 `*.fanbox.cc` 主站规则（因 Pixiv 源站拒绝空/伪造 SNI 返回 `403`/`421`），当前规则库保留 `*pximg.net` 图床直连规则。你可在「设置 → 自定义」中自行补充或覆盖任意规则。

## 从源码构建

需要 Go 1.25.5、`gomobile`、JDK 17、Android SDK (API 36) 与 NDK `27.2.12479018`：

```bash
gomobile init
gomobile bind -trimpath -ldflags="-s -w" -target=android/arm64,android/arm -androidapi 26 \
  -o android/app/libs/cealercore.aar ./android/cealercore
cd android && ./gradlew assembleRelease
```

## 致谢

- [SpaceTimee/Sheas-Cealer](https://github.com/SpaceTimee/Sheas-Cealer)
- [SpaceTimee/Cealing-Host](https://github.com/SpaceTimee/Cealing-Host)
- [xihale/snirect](https://github.com/xihale/snirect)
- 代码移植贡献于 **Eobsyyz**
