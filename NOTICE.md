# 代码与素材说明

六道仙人计时器 v1.5.8

## 代码

Copyright (c) 2026 Liudao Timer contributors

项目代码采用 [MIT 许可](LICENSE)。使用、修改和分发代码时请保留版权及许可声明。安装包内可在「关于 → 查看 MIT 许可」阅读完整文本。

## 图像素材

根据项目提供者的说明，图标和背景由 AI 生成，木头替身相关图层从其提供的游戏录像中提取。以下资源位于 [drawable-nodpi](app/src/main/res/drawable-nodpi) 目录，随源码和 APK 一同提供。

| 文件 | 用途 |
| --- | --- |
| `sage_portrait.png` | 启动图标前景 |
| `sage_background.webp` | 主界面背景和首页预览 |
| `log_ready.png`、`log_grey.png` | 木头替身就绪和冷却状态 |
| `log_flare.png` | 恢复时的高亮 |
| `log_numbers.png`、`log_points.png` | 倒计时数字和奥义点 |

**代码的 MIT 许可不涵盖图像素材。** 图片及其涉及的角色、游戏名称和标识的相关权利归各自权利人所有。列明来源或公开提供文件不代表已获得权利人授权。本项目与游戏开发商、运营商无关联。

分发含有这些图片的源码或安装包前，请自行核实所需授权，或替换为有权使用和分发的素材后重新构建。更换木头替身图集时，请同步核对 [TimerFace.java](app/src/main/java/cn/qike/dou/TimerFace.java) 中的裁切坐标。
