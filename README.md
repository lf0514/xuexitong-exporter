# 学习通整理助手

Android 客户端与用户脚本的开源源码仓库。**clone 后不需要任何外部临时链接即可构建。**

## 目录结构

```
android/     Android 壳工程（Website2APK 模板 + 原生设置页/检查更新），make.sh 构建入口
config/      应用配置 webapk.conf（包名、版本、首页地址、脚本路径）
userscript/  adapter/ 定制用户脚本 + extension/ 浏览器扩展；vendor/ 上游参考；build.sh 产出到 android/scripts
tools/       桌面打包脚本（build_dist.py 等）
```

## 本地构建

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
unset ANDROID_SDK_ROOT

bash userscript/build.sh
cd android && chmod +x gradlew make.sh && ./make.sh build ../config/webapk.conf
# 产物: android/xxtkit.apk（包名 com.xxtkit.webtoapk，versionName 见 config/webapk.conf）
```

## 发布

推送到 `main` 触发 `.github/workflows/release.yml`：构建、校验签名、上传 Actions artifact，并发布 GitHub Release + 更新 `version.json`。连续两次 push 均会重新构建并校验签名。

## 许可

GPL-3.0，见 `LICENSE` 与 `THIRD_PARTY_NOTICES/`。`android/my-release-key.jks` 仅用于保证升级签名一致。
