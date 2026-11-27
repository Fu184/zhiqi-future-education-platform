# 图片素材管理

文件使用英文小写和连字符，按页面用途分类；代码引用网页版本，不直接引用高清原图。首页集中从 `src/data/homeAssets.js` 导入，页眉、页脚和背景图片由 `PortalLayout.vue`、`home-frame.css` 引用。

| 目录 | 用途 |
| --- | --- |
| `brand/` | 慧创教育完整 Logo、网站图标、设计图中的关注二维码 |
| `banners/` | 首页主视觉 `imagination.webp` |
| `banners/archive/` | 旧轮播摄影和其他页面的背景图，保留备用 |
| `news/` | 热点资讯展示图 |
| `courses/` | 人工智能、编程创造、机器人、创意设计、视频公开课 |
| `products/` | 代码报错排查、知识点、项目实操、代码优化 |
| `competitions/` | 成长支持、赛事服务、特长、规划、考试 |
| `teachers/` | 政策研读、课程实施、虚拟教研、教师认证 |
| `photography/` | 研学场景及已有教学摄影 |
| `backgrounds/` | 从提供的轮播图提取的学习插画，用于研学与页脚背景 |
| `originals/home/` | 本次提供的 21 个源文件，按相同分类和语义名称保存 |
| `originals/photography/` | 旧 DSC 原始摄影，重命名为可读的主题名称 |

`asset-manifest.json` 记录原始文件名、归档路径、网页版本、裁切范围与尺寸。原始输入 `图片/图片/` 保留不变；归档副本保持原始分辨率，网页版本裁去透明或白色画布、保持透明通道并输出 WebP。CSS 按设计图控制展示比例。

在项目根目录重新生成：

```powershell
python scripts/prepare-home-assets.py
python scripts/optimize-portal-images.py
```

首页脚本优先读取原始输入文件；原始输入不在时可从 `originals/home/` 重新生成。关注二维码提取自用户给定的首页设计图；已经作为独立 PNG 保存。重新从设计图提取时，脚本读取 `artifacts/design-reference.jpg`（1760 × 5649 的设计图缩略版本），该文件属于本地检查产物，不随源码提交。

旧照片名称对应：`DSC_2630 → pink-blossoms`、`DSC_2744 → spring-branches`、`DSC_0830 → night-bookshop`、`DSC_4070 → portal-landscape`。旧素材来源见 `SOURCES.md`。
