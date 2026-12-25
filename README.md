# 定点定位 · Pinpoint Android

输入经度和纬度，在 Android 设备上测试使用系统定位的应用。支持 Android 8.0 及以上，无需 Root，无联网权限。

Pinpoint is an offline Android mock location app for testing with a fixed WGS-84 position. It uses the Android test provider API and requires no root access.

## 使用

1. 开启手机定位，在开发者选项里的“选择模拟位置信息应用”中选中 **定点定位**。
2. 打开应用，先填经度（−180 到 180），再填纬度（−90 到 90）。使用 WGS-84 十进制度，西经和南纬填负数。
3. 点击 **开始模拟**，允许使用期间访问位置。允许通知后可以在通知栏停止模拟。
4. 切换到待测试应用。需要换位置时，回到定点定位修改数值，点击 **更新坐标**。
5. 测试结束后点击 **停止模拟**。若服务被系统强制终止后定位异常，请在开发者选项中取消模拟位置授权，必要时重启手机。

前台服务约每秒更新一次 GPS 测试位置，并在可用时更新网络定位提供程序。模拟位置会影响其他应用，部分应用会拒绝模拟位置或采用其他定位来源。请仅在有权测试的环境中使用。

最近提交的坐标保存在应用本地，清除应用数据可删除。应用不提供坐标系转换。

## 从源码构建 / Build on Windows

使用 JDK 21、Android SDK Platform 35、Build Tools 35.0.0 和 PowerShell 7。将 `JAVA_HOME` 和 `ANDROID_HOME` 分别指向 JDK 和 Android SDK 根目录。在仓库根目录运行以下命令。

```powershell
$root = (Get-Location).Path
./src/build.ps1 -bt "$env:ANDROID_HOME\build-tools\35.0.0" `
  -platform "$env:ANDROID_HOME\platforms\android-35" `
  -jdk "$env:JAVA_HOME\bin" -out "$root\Pinpoint.apk"
```

脚本会运行坐标测试，生成并验证签名 APK。首次构建会在仓库根目录生成本机签名文件 `pin.p12` 和明文密码文件 `pin.pass`。请妥善保管这两个文件，勿分享或提交。不同签名的安装包无法直接覆盖安装。

The build runs 26 coordinate checks and verifies the signed APK. Keep the generated signing key and password private. Device behavior has not been verified on a physical phone.

## 源码

- [Main.java](src/Main.java) — 界面、授权和本地保存
- [Fix.java](src/Fix.java) — 前台服务、位置更新和停止清理
- [Point.java](src/Point.java) 和 [Check.java](Check.java) — 输入校验与测试

## License

[MIT](LICENSE) © 2026 kiraido

## 用途说明

本项目仅供学习和测试使用。请在获得授权的环境中使用，并遵守相关法律法规及平台规则。
