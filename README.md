> [!IMPORTANT]
> **许可证声明 / License**
>
> - 源代码 / Source code: [GNU General Public License v3.0](LICENSE)
> - 美术资产 / Art assets: 版权归画师 [白宵燿夜（Shirayoi=Kaguya）](https://www.pixiv.net/users/3850666) 所有，采用 [CC BY-NC 4.0](LICENSE-ART)。本仓库**不包含**任何美术资产。
> - 上游仓库 / Upstream: https://github.com/qbyoffice/KaguyaSilentRavenSkin

# 渡鸦疫医 · 杀戮尖塔 1 移植版

> 一名渡鸦疫医，从尖塔 2 走进了尖塔 1。

本仓库是 [KaguyaSilentRavenSkin](https://github.com/qbyoffice/KaguyaSilentRavenSkin)（杀戮尖塔 2）的**非官方尖塔 1 移植**的源码仓库：
它把原 mod 的 Spine 立绘烘焙成尖塔 1 能读的「逐帧骨架」，替换选人界面、战斗、商店与营地立绘。

## 致谢

- 原画：白宵燿夜（Shirayoi=Kaguya） — https://www.pixiv.net/users/3850666
- 原 mod 动画：小丧狗
- 原 mod 程序：文和（VIN）、AOShiRo
- 上游仓库：https://github.com/qbyoffice/KaguyaSilentRavenSkin

本仓库仅包含**移植层代码与烘焙工具**，不含原画素材。

## 这是什么

尖塔 1 的角色立绘由 Spine 3.4 骨架驱动，而原 mod 的素材是 Spine 4.2 的二进制骨架，
两者格式不兼容（运行时会 `EOFException` 或图集格式报错）。因此移植采用「离线烘焙」路线：

```
Spine 4.2 骨架 ──(spine-core 4.2)──> 每帧世界坐标/UV/三角形
        └──(numpy 光栅化)──> PNG 帧 ──(打包)──> spine 3.4 逐帧骨架 + 图集
```

产出的 `skeleton.json` 里只有一个骨骼、一个槽位，动画通过「换附件」播放，尖塔 1 原生可读。

## 已实现的部分

| 场景 | 实现方式 | 资源 |
|---|---|---|
| 选人界面 | 全屏帧序列，RGB565 流式上传 | 1440×900，18 fps |
| 战斗 | `AbstractPlayer.loadAnimation` 换骨架 | 250 级画布，24 fps，8 段动画 |
| 事件 / 剧情 | 同上（`AbstractPlayer.render` 也触发装载） | 同上 |
| 商店 | 玩家立绘换看店动作 | `relaxed_loop` |
| 营地 | `renderShoulderImg` 替换为营地坐姿骨架 | 三章各一套 |
| 死亡 | 拦截 `playDeathAnimation` 播 `Death` | 0.75× 速度 |
| 连打出牌 | 新攻击立即打断上一段 | 仅视觉，不影响结算 |

## 不含美术资源（重要）

本仓库**不附带** `KaguyaSilent_assets`。原因：

1. 美术资产为 CC BY-NC 4.0，禁止商业使用，且不得用于 AI 训练；
2. 上游作者明确表示不发布差分/NSFW 版本，本仓库同样不重新分发相关内容。

你需要**自行持有原 mod 的 `.pck`**（来自上游发布渠道），然后用 `tools/` 在本地生成资产。

## 目录结构

```
src/main/java/kaguya/     移植层代码（7 个类）
tools/extract/            从 pck 解包骨架/图集/贴图
tools/render/             导出几何 → 光栅化 → 打包逐帧骨架 / 选人帧
tools/verify/             离线校验（图集、区域、播放、帧数）
docs/                     预览图
```

### 代码说明

| 类 | 作用 |
|---|---|
| `KaguyaInit` | 模组入口、两个开关（R18 / 去面具）持久化、徽章 |
| `KaguyaSkin` | 反射接入 Feminization 的皮肤切换列表 |
| `KaguyaSelect` | 选人背景动画（解码线程 + 双缓冲 + 铺满屏幕） |
| `KaguyaBattleRig` | 战斗骨架装载、Idle/低血/攻击/受击/死亡调度 |
| `KaguyaMerchant` | 商店里把玩家立绘换成看店动作 |
| `KaguyaRest` | 营地坐姿立绘 |
| `KaguyaRigPack` | TextureReplacer 贴图包（营地三章场景图） |

## 构建

需要 JDK 8+ 与以下依赖（放 `libs/`）：

- `desktop-1.0.jar`（游戏本体）
- `ModTheSpire.jar`
- `BaseMod.jar`
- `TextureReplacer.jar`

```powershell
# Windows
./build.ps1
```

产物：`build/KaguyaSilent.jar`（只含代码，不含资产）。

## 生成资产（需要自备原 mod 的 pck）

```powershell
# 1) 解包
python tools/extract/pck.py <SilentSkinMod.pck> <extract-dir>

# 2) 解出 atlas 与贴图
python tools/extract/unwrap_atlases.py <extract-dir>
python tools/extract/extract_pages_digest.py
python tools/extract/map_skels.py

# 3) 导出几何并烘焙（示例：战斗普通）
node tools/render/dump_animation_frames.mjs <rig.spskel> <atlas> out.jsonl 24 "idle_loop,attack,attack_sovereign,cast,hurt,die,low_health_loop,shiv"
python tools/render/build_rig_v3.py out.jsonl x <page.png> <out-dir> 0.30 1.0 25 yyyyyy 1 4 1.0
```

完整批量流程见 `tools/render/stage_kaguya.ps1` 与 `tools/render/stage_kaguya_select.py`。

### 校验

```powershell
python tools/verify/verify_kaguya042.py
java -cp "<game>/desktop-1.0.jar;build-validate" ValidateKaguyaPlayback <rig-dir>...
```

`ValidateKaguyaPlayback` 会真的用游戏自带的 Spine 运行库装载骨架并推进动画，
检查每段动画确实会切换附件（即「不是一张静图」）。

## 已知限制

- 逐帧烘焙本质上是「翻书动画」：帧率固定、不能像骨骼那样任意插值；
- 营地立绘为**额外绘制**（原版营地面板不画角色），位置与尺寸按场景手工对齐；
- 商店里玩家立绘用的是 `relaxed_loop` 看店动作，原商人 NPC 保持原样；
- 不同显示器比例下选人背景以「铺满」为准则，会裁掉超出的边缘。

## 许可证

- 代码：GPL-3.0（见 [LICENSE](LICENSE)），任何衍生作品须继续使用 GPL-3.0 并提供对应源码。
- 美术：CC BY-NC 4.0（见 [LICENSE-ART](LICENSE-ART)），署名、非商业、禁止 AI 训练。

本仓库与 Mega Crit、上游作者均无隶属关系；《Slay the Spire》相关权利归 Mega Crit 所有。
