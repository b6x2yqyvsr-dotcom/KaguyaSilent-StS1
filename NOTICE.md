# NOTICE

本仓库是 [KaguyaSilentRavenSkin](https://github.com/qbyoffice/KaguyaSilentRavenSkin) 的
**非官方**《杀戮尖塔 1》移植层的源码仓库。

## 上游

- 原名：渡鸦疫医 · KaguyaSilentRavenSkin（《杀戮尖塔 2》模组）
- 仓库：https://github.com/qbyoffice/KaguyaSilentRavenSkin
- 原画：白宵燿夜（Shirayoi=Kaguya） https://www.pixiv.net/users/3850666
- 动画：小丧狗
- 程序：文和（VIN）、AOShiRo

## 本仓库的性质

- 仅包含移植层代码（Java）与离线烘焙工具（Node/Python）；
- **不包含**任何原画、立绘、动画帧、图集或从原 mod 派生的美术文件；
- 不重新分发原 mod 的 `.pck`；
- 与上游作者、Mega Crit 均无隶属关系。

## 对上游素材的改动（CC BY-NC 4.0 要求声明）

使用者在本机用 `tools/` 处理自己持有的原 mod 素材时，会发生以下**技术性改动**：

1. Spine 4.2 二进制骨架被转换为世界坐标几何，再光栅化为 PNG 帧；
2. 帧序列被重新打包为 Spine 3.4 逐帧骨架（单骨骼 / 单槽位 / 换附件动画）；
3. 图集被重新排布（裁剪透明边距、加 4px 内边距、按 1024 分页）；
4. 视觉元素的取舍：排除原骨架中与角色无关的地面板（`yyyy*`）槽位、
   在「去面具」模式下不渲染 `mianj*` 槽位。

上述改动仅影响索引与排版，不改变原画内容。

## 商标

《Slay the Spire》及其素材版权归 Mega Crit 所有。本仓库不包含游戏本体文件。
