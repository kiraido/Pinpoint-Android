# 定点定位 · Pinpoint Android

输入经度和纬度，在 Android 设备上测试使用系统定位的应用。支持 Android 8.0 及以上，无需 Root，无联网权限。

Pinpoint is an offline Android mock location app for testing with a fixed WGS-84 position. It uses the Android test provider API and requires no root access.

## 使用

1. 开启手机定位，在开发者选项里的“选择模拟位置信息应用”中选中 **定点定位**。
2. 选择输入坐标系。手填时先填经度（−180 到 180），再填纬度（−90 到 90），西经和南纬填负数。也可使用 **粘贴识别**。核对下方 WGS-84 预览。
3. 点击 **开始模拟**，允许使用期间访问位置。允许通知后可以在通知栏停止模拟。
4. 切换到待测试应用。需要换位置时，回到定点定位修改数值，点击 **更新坐标**。
5. 测试结束后点击 **停止模拟**。如果提示清理未完成，按下方说明处理。

## 1.2 坐标识别与换算

点击 **粘贴识别** 时才会读取剪贴板中的一条文本。可在弹窗中编辑，点击 **识别** 后只填入两个输入框。每次识别一组，最多 512 个字符。不解析地图链接或批量列表。

| 输入示例 | 识别结果 |
|---|---|
| `111.84,26.58` 或 `111.84 26.58` | 经度 111.84，纬度 26.58 |
| `26.58,111.84` 或 `纬度：26.58 经度：111.84` | 自动调整顺序 |
| `111°50′24″E 26°34′48″N` | 经度 111.84，纬度 26.58 |
| `西经75度30分 南纬15度45分` | 经度 −75.5，纬度 −15.75 |
| `80,30` | 两种顺序都有效，需选择经纬度顺序 |

使用 **经纬互换** 可交换输入框。手填时如果纬度超过 ±90° 且互换后有效，点击开始或更新会提示互换。标注明显矛盾、分秒达到 60 或超出范围的数据不能提交。

请按数据来源选择 WGS-84、GCJ-02 或 BD-09 经纬度。仅凭数值无法确定坐标系。切换来源会重新解释输入值，输入框保持不变。**查看并复制三种坐标** 可查看并复制任一结果。所有复制结果均为经度在前、纬度在后的纯文本，不含坐标系标签。

位置服务统一接收 WGS-84。最近提交的原始输入及其来源保存在本机，1.0 和 1.1 的旧数据按 WGS-84 读取。转换、编辑或互换不会自动更新运行中的模拟。

离线换算为近似值，适用于常见中国大陆点位。程序用东经 72.004° 至 137.8347°、北纬 0.8293° 至 55.8271° 的矩形粗筛，不能据此判断行政边界。区域之外或换算结果越界时会提示改用 WGS-84。全球范围内的 WGS-84 直接输入不受此限制。显示的小数位数不代表实际定位精度。百度输入为 BD-09 经纬度，不能填写墨卡托平面坐标。

## 运行与停止

- 首页分开显示系统定位、应用位置权限和模拟位置应用设置。通知未授权时，可在应用内停止模拟。
- 运行时显示本次时长和生效坐标。更新坐标不会重置计时。连续点击会被短暂拦截。
- **复制输入坐标** 按经度、纬度的顺序复制，使用英文逗号分隔。运行中 **复制生效坐标** 只复制当前模拟的 WGS-84 值，忽略尚未提交的修改。
- **清空输入** 同时删除本地保存的经纬度。正在运行的模拟会继续，需单独点击 **停止模拟**。
- 如果撤销授权或进程中断，应用会根据本地记录提示可能尚未清理的 GPS 或网络测试定位。请在开发者选项中重新选中 **定点定位**，返回点击 **重试清理**。清理后确认系统定位正常。如仍有异常，请取消模拟位置授权，必要时重启手机。应用不会在进程重启后自动恢复模拟。

前台服务约每秒更新一次 GPS 测试位置，并在可用时更新网络定位提供程序。模拟位置会影响其他应用，部分应用会拒绝模拟位置或采用其他定位来源。请仅在有权测试的环境中使用。

## 从源码构建 / Build on Windows

使用 JDK 21、Android SDK Platform 35、Build Tools 35.0.0 和 PowerShell 7。将 `JAVA_HOME` 和 `ANDROID_HOME` 分别指向 JDK 和 Android SDK 根目录。在仓库根目录运行以下命令。

```powershell
$root = (Get-Location).Path
./src/build.ps1 -bt "$env:ANDROID_HOME\build-tools\35.0.0" `
  -platform "$env:ANDROID_HOME\platforms\android-35" `
  -jdk "$env:JAVA_HOME\bin" -out "$root\Pinpoint.apk"
```

脚本会运行坐标及模拟服务逻辑测试，生成并验证签名 APK。默认首次构建会在仓库根目录生成本机签名文件 `pin.p12` 和明文密码文件 `pin.pass`。如需沿用外部签名，在命令末尾添加 `-signingDir "签名目录的绝对路径"`，该目录须包含上述两个文件。请妥善保管这两个文件，勿分享或提交。不同签名的安装包无法直接覆盖安装。

The build runs 211 checks covering coordinate validation, session logic with fake providers, pair recognition and offline conversions. It also verifies the signed APK. Keep signing files private. Physical device behavior has not been verified.

## 源码

- [Main.java](src/Main.java) — 界面、授权和本地保存
- [Fix.java](src/Fix.java) — 前台服务和 Android 定位接口
- [Session.java](src/Session.java) — 启停、计时、异常处理和清理状态
- [PairReader.java](src/PairReader.java) — 整段文本识别、度分秒和经纬顺序判定
- [Coordinates.java](src/Coordinates.java) — 离线近似换算和 WGS-84 输出。正向测试采用 [coordtransform 公开样例](https://github.com/wandergis/coordtransform)。
- [Point.java](src/Point.java) 和 [Check.java](Check.java) — 输入校验与测试

## License

[MIT](LICENSE) © 2026 kiraido

## 用途说明

本项目仅供学习和测试使用。请在获得授权的环境中使用，并遵守相关法律法规及平台规则。
