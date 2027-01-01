# 知习 · Android 离线复习 v1.2.0（源码）

适用 Android 6.0（API 23）及以上。内置 787 道题与复习资料：马原 67、新闻学概论 260、中外新闻传播史 260、新闻采访与写作 200。支持复习资料、答题练习、错题本、收藏、深色模式和本地备份。无需服务器，无网络权限。v1.1.0 新增原创玻璃风界面、悬浮导航、学习进度环和深色玻璃主题；沿用 v1.0.0 签名和本地数据。

## 平板与响应式布局

手机窄屏保留悬浮导航，横屏/平板自动切换侧边栏；大屏支持章节目录与资料正文分栏、题目与答题卡分栏。Android 调整窗口大小与旋转时保持当前练习。玻璃主题与深色模式一致。

v1.2.0 尚未使用原签名密钥构建 APK，下面的安装链接仍为已签名的 v1.1.0；请在原签名环境完成构建后更新安装包（勿使用不同签名覆盖安装）。

## 安装

在本私有仓库中下载 [zhixi-review-v1.1.0.apk](releases/zhixi-review-v1.1.0.apk)，转到安卓手机安装。安装包已签名并通过签名验证及核心逻辑测试，尚未进行手机实机测试。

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

本分支与 main 网页部署分离，不将个人复习题库发布到 GitHub Pages。
