# cosine

一个在手机上写 HTML、就能打包成安卓安装包的编辑器。纯 Android framework Java 编写，不依赖 AndroidX。

当前版本 1.13.0，最低支持安卓 8.0（API 26）。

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
```

## 构建

需要 JDK 17、Gradle 8.7、Android SDK Build-Tools 34。

```
gradle :app:assembleRelease --offline
```

签名见仓库外的文档，证书不进仓库。

## 下载

安装包与文档见项目主页的下载页，历史版本在「发行版」。

## 说明

应用内打包安装属于应用分发行为，上架国内应用商店需要软著与 APP 备案，当前通过自建下载页分发。
