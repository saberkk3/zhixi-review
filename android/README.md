# 知习 · Android 离线复习 v1.3.1

适用 Android 6.0（API 23）及以上。内置 787 道题与复习资料：马原 67、新闻学概论 260、中外新闻传播史 260、新闻采访与写作 200。支持复习资料、答题练习、错题本、收藏、深色模式和本地备份。离线功能无需网络；账号同步启用时仅通过 Android 原生 HTTPS 请求访问 GitHub API。v1.1.0 新增原创玻璃风界面、悬浮导航、学习进度环和深色玻璃主题；沿用 v1.0.0 签名和本地数据。

## 平板与响应式布局

手机窄屏保留悬浮导航，横屏/平板自动切换侧边栏；大屏支持章节目录与资料正文分栏、题目与答题卡分栏。Android 调整窗口大小与旋转时保持当前练习。玻璃主题与深色模式一致。

v1.3.1 沿用原签名，精简首页、设置、资料和题库界面的重复文案，将连接帮助和资料来源折叠；题库、进度和同步行为不变。

## 安装

请从 [GitHub Releases](https://github.com/saberkk3/zhixi-review/releases) 下载已签名 APK。，转到安卓手机安装。安装包已签名并通过签名验证及核心逻辑测试，尚未进行手机实机测试。

## 账号同步（Android）

1. 在 GitHub 新建独立 **Private** 仓库（例如 `saberkk3/zhixi-sync`），选择添加 README 初始化。不要用公开的 `zhixi-review`。
2. 在 GitHub Settings → Developer settings → Personal access tokens → Fine-grained tokens 创建令牌，Repository access 只选择同步仓库；Repository permissions 的 Contents 设为 Read and write。请勿将令牌发送到聊天或提交到仓库。
3. 安装 App，设置 → 账号同步，填写 `所有者/仓库名` 和令牌，连接后可立即同步，或打开每两天自动同步。其他设备使用同一 GitHub 账号、同一私有仓库，可用各自的细粒度令牌。
4. 令牌仅存放于设备 Android Keystore 加密后的私有存储，不写入备份或题库。每次连接、同步都会检查仓库私有状态。仅传输学习事件、收藏和重置记录；不上传试题原文。旧版本的历史累计次数作为迁移基线，多设备相同旧记录不会重复累计。
5. Android JobScheduler 在联网且系统允许后台执行时约每 48 小时同步；如果系统延迟或设备离线，下次打开 App 时自动补查。手动点击立即同步不受 48 小时限制。同步失败仍可离线刷题。后台调度、真实 GitHub 登录和跨设备联网尚待实机验证。
6. 当前单个云端进度文件限约 850 KB，记录过大时会提示失败并保留本地进度。请勿公开私有同步仓库。进度同步依赖题目 ID 相同，自定义题库需通过原有备份/导入方式在各设备保持一致。
## 目录

- `assets/`：离线网页界面、题库与背诵资料
- `src/`：Android WebView 原生外壳
- `res/`：应用图标
- `AndroidManifest.xml`：应用配置
- `releases/`：已签名安装包

## 本地构建（Linux / macOS shell）

使用 JDK 17、Android SDK Platform 35、Build Tools 36.0.0（需已安装），并设置 `ANDROID_HOME`。以下命令在本目录执行：

```bash
set -e
BT="$ANDROID_HOME/build-tools/36.0.0"
JAR="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p build/{gen,classes,dex}
"$BT/aapt" package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 23 --output build/dex $(find build/classes -name '*.class')
"$BT/aapt" package -f -M AndroidManifest.xml -S res -A assets -I "$JAR" -F build/unsigned.apk
(cd build/dex && "$BT/aapt" add ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks /path/to/your-keystore.jks --out build/zhixi-review.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/zhixi-review.apk
```

签名密钥及密码不在仓库中。更新已安装的 APK 必须使用原签名密钥，并提升 versionCode。若使用不同密钥，需要卸载旧版后安装（先备份学习记录）。

本分支与 main 网页部署分离。源码仓库可公开，但同步数据必须放在独立私有仓库，不能把私有同步仓库改为公开。



