# cosine

一个在手机上写 HTML、就能打包成安卓安装包的编辑器。纯 Android framework Java 编写，不依赖 AndroidX。

当前版本 **1.39.0**（versionCode 54），最低支持安卓 5.0（API 21）。

五个版本共用同一套源码，用 Gradle flavor 出包，包名互不相同可同装：

| flavor | 包名 | 桌面名字 | 差异 |
|---|---|---|---|
| normal | top.cosine.editor | cosine | 功能全开 |
| opt | top.cosine.editor.opt | cosine 优化版 | 只留编辑、预览、保存、打包 |
| hard | top.cosine.editor.hard | cosine 高难版 | 全开 + 创作台手写 ffmpeg 参数 |
| wifi | top.cosine.editor.wifi | cosine WIFI 版 | 编程功能 + 网络 / 蓝牙 / 局域网互传 |
| full | top.cosine.editor.full | cosine 全面版 | 一个包装五种模式，随时切换 |

## 能做什么

- 工程管理：新建、重命名、删除，每个工程独立存放文件
- 多文件编辑：index.html、style.css、app.js 分开写，也能自己加任意文件
- 实时预览：改完直接看效果，可切手机 / 平板 / 全宽三种宽度
- 打包 APK：一键把工程打成能装到手机上的安卓安装包
- 模板库：网页框架（Vue、React、Bootstrap、Tailwind、Three.js、Chart.js 等）与娱乐模板（音乐播放器、抽奖转盘、猜数字、打地鼠、番茄钟）
- 新手指引：每个模板自带标注，指出文件用途和引用关系
- 网页入口：把工程预设成打开某个网址，预览直接进那个页面
- 设置：主题色四选一、界面缩放、存储与缓存统计、隐私政策

## 目录结构

```
app/src/main/java/top/cosine/editor/
  MainActivity.java      主页与设置
  ProjectActivity.java   工程页与文件列表
  PreviewActivity.java   预览、文件选择、新手指引
  CodeEditor.java        带行号的编辑器
  Pack.java              打包 APK
  SelfSigned.java        自签名证书
  ApkSignerWrapper.java  v2/v3 签名
  Store.java             数据存储、包名校验
  Templates.java         模板与框架
  Privacy.java           隐私政策
  Ui.java                主题色与通用控件
  MediaCore.java         ffmpeg 命令与执行（含 stripBinary）
  VideoNative.java       MediaExtractor + MediaMuxer 无重编码裁剪
  MediaViewActivity.java 视频预览与投屏
  StudioActivity.java    创作台（音频 / 图片 / 视频 / 文字）
  MusicDemoActivity.java 体验音乐：原始 zip 解压成工程
  WebServer.java         本机 127.0.0.1 静态服务
  Dlna.java              DLNA 投屏（SSDP + SOAP）
  Opener.java            按扩展名分流打开文件
  Saver.java             保存到相册 / 工程目录
```

## 构建

需要 JDK 17、Gradle 8.7、Android SDK Build-Tools 34。

```
gradle :app:assembleRelease --offline
```

签名见仓库外的文档，证书不进仓库。

## 下载

## 在线更新数据库

版本中心（在线，含 1.0.0–1.39.0 全部更新说明、最新安装包与完整包下载、版本比对）：

https://1118xy.github.io/cosine/


最新发布：[GitHub Releases](https://github.com/1118xy/cosine/releases) ｜ [Gitee Releases](https://gitee.com/xyxhtjdghsioks/cosine/releases)

网盘备用：夸克 `https://pan.quark.cn/s/a2f312b7f228` ｜ 百度 `https://pan.baidu.com/s/1ROE3BtrIYcO3-t9rzzj2yg`（1689）

所有压缩包解压密码 **1689**。

## 构建三个版本

```
gradle :app:assembleNormalRelease
gradle :app:assembleOptRelease
gradle :app:assembleHardRelease
```

## 说明

应用内打包安装属于应用分发行为，上架国内应用商店需要软著与 APP 备案，当前通过自建下载页分发。
