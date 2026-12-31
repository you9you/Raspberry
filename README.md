# Raspberry
Android TV 投屏

> **版本说明**：主分支（`master`）的新版本已迁移至 Media3 ExoPlayer + jUPnP，
> **最低系统要求 Android 8.0（API 26）**（jUPnP 3.x/4.x 的硬性要求）。
> 旧版本（ijkplayer + Cling，API 21+）已冻结至 [`legacy`](https://github.com/you9you/Raspberry/tree/legacy) 分支，不再更新。

## 简介

接收并根据DLNA数据中的URL播放视频（俗称投屏播放）

## 特性

- 遥控器导航上下键对应进度条显示/隐藏
- 遥控器导航左右键对应后退/快进
- 部分视频无法后退或快进，但可以暂停(例如*央视频*)

## 未来计划

- [x] 迁移至[jupnp](https://github.com/jupnp/jupnp)（4.0.0）
- https://github.com/jupnp/jupnp/blob/main/website/docs/android.md
- 客户端[upnpcast](https://github.com/yinnho/UPnPCast/blob/master/README_zh.md)
- [x] 迁移至[exoplayer](https://developer.android.google.cn/media/implement/playback-app)（Media3 1.11.2）
- [ ] 手动设置是否开启opensles、硬解
- [ ] strings.xml
- [ ] 控制端接口处理
- [ ] 手机控制暂停播放
- [ ] 支持调用其他播放器
- bugs:
  - [ ] 有的视频莫名其妙快进几秒(Logcat会显示已有DNS缓存但找不到路由)
  - [ ] 开始播放的前几秒掉帧并无声音(原因：opensles)
  
  
  https://github.com/devin1014/DLNA-Cast

## 版本 / 架构

- API 26+（Android 8.0 起；旧版 API 21+ 见 `legacy` 分支）
- 通用 APK（无 ABI 过滤、无随包原生库）：`arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64` 均可安装，解码走系统 MediaCodec

## 开源许可 / 来源信息

| Repositories                                       | License                                                      |
| -------------------------------------------------- | ------------------------------------------------------------ |
| [jUPnP](https://github.com/jupnp/jupnp)            | [LGPL](http://www.gnu.org/licenses/lgpl-2.1.html)            |
| [Media3](https://github.com/androidx/media)        | [Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0)    |

> 旧栈（`legacy` 分支）：ijkplayer（GPLv2）、Cling（LGPL）

> Icon made by [Freepik](https://www.flaticon.com/authors/freepik) from [www.flaticon.com](http://www.flaticon.com/)

> - [kgplayer](https://github.com/JustForYouT/kgplayer) 
> - [Myijkplayer](https://github.com/979451341/Myijkplayer)
> - [View显示隐藏渐变动画](https://www.jianshu.com/p/d4b54d65fb89)
