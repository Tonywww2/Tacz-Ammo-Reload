# TacZ: Caliber Ammo / TacZ：火力重塑

> 为 **Timeless and Classics Zero (TacZ)** 打造的「口径 (Caliber)」弹药系统。
> Minecraft 1.20.1 Forge / 1.21.1 NeoForge · 依赖对应版本 TacZ

`TacZ Caliber Ammo` 把 TacZ 的伤害归属从「枪决定一切」改成「**口径 + 弹种**」：
枪只负责认它能吃哪种口径，真正的伤害、护甲穿透、爆头倍率、后坐力、精度、初速、弹丸数都写在**弹药**上。
于是同一把枪、同一口径下的不同弹种（FMJ / JHP / AP / 曳光 / 霰弹……）会有各自的性能，
混装弹匣时还能**逐发按装填顺序**生效。

---

## 目录

- [核心理念](#核心理念)
- [环境与依赖](#环境与依赖)
- [给玩家](#给玩家)
- [给枪包开发者](#给枪包开发者如何兼容本项目)
  - [现有口径列表](#现有口径列表)
- [弹药效果与脚本](#弹药效果与脚本-effects)
- [给模组开发者](#给模组开发者如何兼容本项目)
- [构建与数据生成](#构建与数据生成)
- [用 AI Agent 与 Skills 高效开发](#用-ai-agent-与-skills-高效开发)
- [许可](#许可)

---

## 核心理念

原版 TacZ 的伤害基本由枪的数据决定，弹药差异有限。本项目引入一层「口径」抽象：

```
枪 (Gun) ──认领──▶ 口径 (Caliber) ──包含──▶ 多个弹种 (Ammo variant)
                                              每个弹种自带：
                                              伤害 / 护甲穿透 / 爆头倍率 / 穿透数
                                              后坐力% / 精度% / 初速 / 弹丸数
```

- **枪** 只声明「我接受哪个/哪些口径」。
- **弹种** 是同口径下的具体子弹，携带全部数值；换不同弹种就是换性能。
- **混装弹匣**：一梭子里可以有多种弹种，开火时按装填顺序**逐发**取用各自的数值（连发、霰弹每一粒都独立）。

内容层完全通过**数据包**驱动（弹药 / 口径 / 配方 JSON），逻辑层通过 **Mixin** 挂接 TacZ，
弹种共用 TacZ 原生物品，以 `ammoId` 区分。TCA 另行注册弹药包与对应菜单。

当前内置内容规模：**38 个口径 / 244 个弹种 / 243 个制枪台配方**。两个节点的测试会对照官方默认包检查弹药 ID 映射。

---

## 环境与依赖

| Minecraft | 加载器 | Java | TacZ |
| --- | --- | --- | --- |
| 1.20.1 | Forge `[47,)` | 17 | 官方 `1.2.0-hotfix2`（`10115732`） |
| 1.21.1 | NeoForge `21.1.235` | 21 | 官方 `1.2.0-hotfix2`（`10115790`） |

> 工程用 Stonecutter 管理共享源码，Forge 使用 Architectury Loom，NeoForge 使用 ModStitch + ModDevGradle。加载器与版本差异集中在
> `com.tacz_caliber_ammo.platform` 包，并使用 Stonecutter 条件注释；默认活动节点仍为 `1.20.1-forge`。

---

## 给玩家

### 安装

1. 安装 Forge 1.20.1 或 NeoForge 1.21.1，并选择本 mod 对应版本的 jar。
2. 把对应 Minecraft/加载器版本的 **TacZ** 与本 mod 一起放进 `mods/`。
3. 启动即可，无需额外配置。

### 你会注意到的变化

- **弹种决定性能**：同口径不同弹种，伤害 / 穿甲 / 爆头 / 后坐力 / 精度 / 初速 / 弹丸数各不相同。
- **混装逐发生效**：弹匣里混装多种弹种时，按装填顺序一发一发地取用对应数值。
- **物品提示 (Tooltip)**：悬停弹药会显示它的口径与各项数值；悬停枪会显示它接受的口径。
  后坐力 / 精度等带符号数值会用颜色区分优劣。
- **制枪台配方**：所有弹种都能在 TacZ 的**制枪台 (Gun Smith Table)** 合成。
  穿甲越高的弹（如 AP 弹）需要越多的铜锭，且会额外消耗铁粒，作为高性能的代价。
- **退弹**：使用 TacZ 自带的退弹操作。混装弹药按实际弹种优先归还到匹配的弹药箱，剩余物品按 TacZ 规则返还。更换扩容弹匣只退弹匣，保留膛内弹。
- **创造模式换弹**：优化为「背包里有对应弹药时优先消耗背包弹药」，没有时才走创造无限装填。

### 配置

配置文件：`config/tacz_caliber_ammo-common.toml`

| 配置项 | 默认 | 说明 |
| --- | --- | --- |
| `caliber_resolution.enableFuzzyCaliberMatch` | `true` | 是否启用「模糊匹配」兜底（按枪/弹 id 归一化 token 猜口径）。关掉后无法被前三级解析的枪直接归为 `none`。 |
| `ballistics.bulletSpeedScale` | `0.50` | 把弹药初速 (m/s) 换算成 TacZ 内部速度单位的系数。最终速度 = `初速 × 本值 ÷ 20` (格/tick)。 |
| `ballistics.ballisticCoefficientScale` | `2000` | 弹道系数乘数 `x`：有效 BC = 弹药 `ballisticCoefficient` × `x`。`x` 越大伤害随距离衰减越慢（远距离更耐打）。 |
| `ballistics.rangeDecayRate` | `1.25` | 优势射程外的伤害衰减率 `y`：`伤害 = 基础 / (1 + (y/(BC×x)) × 超出格数)`。`y` 越大衰减越陡；`y = 0` 关闭超程伤害衰减。 |
| `ballistics.enableSpeedDecay` | `true` | 是否启用逐弹「飞行速度衰减」（子弹飞行中减速，由弹道系数驱动；与上面的伤害衰减相互独立）。 |
| `ballistics.speedDecayScale` | `0.00055` | 速度衰减系数 `k`：每格速度损失斜率 = `k / BC`。`k` 越大所有弹减速越快；`k = 0` 关闭减速。 |
| `ballistics.speedDecayLifeRefSpeed` | `40` | 开启速度衰减时按初速反比延长子弹寿命的参考初速（格/tick），避免低速高抛弹（如 RPG）中途消失；`0` = 不延长。 |
| `ballistics.speedDecayLifeMaxMult` | `16` | 上述寿命延长倍率的上限。 |

---

## 给枪包开发者（如何兼容本项目）

好消息：**你可以零改动兼容**。如果你的枪使用 TacZ 原生弹药，本 mod 会自动为它找到口径；
如果你想让自己的枪/弹药获得完整的口径 + 弹道体验，则按下文主动适配。

### 现有口径列表

当前内置 38 个常规口径：

```text
tacz_caliber_ammo:12_70
tacz_caliber_ammo:12_7x108
tacz_caliber_ammo:12_7x55
tacz_caliber_ammo:20_70
tacz_caliber_ammo:23x75_r
tacz_caliber_ammo:26_75
tacz_caliber_ammo:30x29
tacz_caliber_ammo:40x46
tacz_caliber_ammo:40_vog_25
tacz_caliber_ammo:4_6x30
tacz_caliber_ammo:5_45x39
tacz_caliber_ammo:5_56x45
tacz_caliber_ammo:5_7x28
tacz_caliber_ammo:5_8x42
tacz_caliber_ammo:6_8x51
tacz_caliber_ammo:72_5
tacz_caliber_ammo:7_62x25
tacz_caliber_ammo:7_62x39
tacz_caliber_ammo:7_62x51
tacz_caliber_ammo:7_62x54r
tacz_caliber_ammo:7_92x57_mauser
tacz_caliber_ammo:9x18
tacz_caliber_ammo:9x19
tacz_caliber_ammo:9x21
tacz_caliber_ammo:9x39
tacz_caliber_ammo:9_3x64
tacz_caliber_ammo:d22_wmr
tacz_caliber_ammo:d300_blk
tacz_caliber_ammo:d308_marlin
tacz_caliber_ammo:d30_06
tacz_caliber_ammo:d338
tacz_caliber_ammo:d357
tacz_caliber_ammo:d366_tkm
tacz_caliber_ammo:d45_70
tacz_caliber_ammo:d45_acp
tacz_caliber_ammo:d500_magnum
tacz_caliber_ammo:d50_ae
tacz_caliber_ammo:d50_bmg
```

另有两个特殊口径 ID：

| ID | 用途 |
| --- | --- |
| `tacz_caliber_ammo:none` | 无法解析或尚未配置口径时的兜底标识。 |
| `tacz_caliber_ammo:universal` | 供万用弹使用，不注册为常规口径，也不参与常规口径匹配。 |

### 口径解析：四级优先链

给一把枪找口径时，本 mod 按优先级从高到低依次尝试，命中即止，全部落空则归为 `tacz_caliber_ammo:none`：

| 级别 | 来源 | 说明 |
| --- | --- | --- |
| Tier 1 | `modify_gun_caliber` 独立数据包 | 最高优先，直接指定「枪 → 口径」 |
| Tier 2 | 枪 index JSON 的 `calibers` 字段 | 在枪自己的数据里声明 |
| Tier 3 | 弹药的 `caliber` 字段 / 内置原生映射表 | 由枪的默认弹药推出口径（含 19 条 TacZ 原生弹映射） |
| Tier 4 | 模糊匹配（可在配置关闭） | 按 id token 归一化猜测，保守命中 |

### 方式 A：给弹药加字段（推荐）

TacZ 用 Gson 解析弹药 index JSON 且**忽略未知字段**，因此你只需在自己的弹药 index JSON
（`data/<你的命名空间>/index/ammo/<口径>/<型号>.json`）里加上本 mod 认识的字段：

```json
{
  "caliber": "7_62x25",
  "baseDamage": 4.5,
  "armorIgnore": 0.45,
  "headShotMultiplier": 1.45,
  "pierce": 1,
  "recoil": 0,
  "accuracy": 0,
  "speed": 940,
  "pelletCount": 1,
  "ballisticCoefficient": 0.31,

  "display": "tacz_caliber_ammo:7_62x25_display",
  "name": "ammo.tacz_caliber_ammo.7_62x25.m995",
  "sort": 10,
  "stack_size": 60
}
```

上半部分是本 mod 扩展字段，下半部分是 TacZ 原有字段（照常填写）。扩展字段说明：

| 字段 | 类型 | 默认 | 含义 |
| --- | --- | --- | --- |
| `caliber` | string | 无则不识别为口径弹 | 口径 id；不带命名空间时默认 `tacz_caliber_ammo` |
| `baseDamage` | float | `0` | 基础伤害 |
| `armorIgnore` | float (0–1) | `0` | 护甲穿透比例 |
| `headShotMultiplier` | float | `1` | 爆头伤害倍率 |
| `pierce` | int | `1` | 可穿透的实体数 |
| `recoil` | float | `0` | 后坐力修正 %（带符号；正数 = 后坐力更大）。映射：`后坐力 × (1 + recoil/100)` |
| `accuracy` | float | `0` | 精度修正 %（带符号，可 >100；正数 = 更准）。映射：`散布 ÷ (1 + accuracy/100)` |
| `speed` | float | `0` | 初速原始值 m/s；`0` = 沿用枪默认 |
| `pelletCount` | int | `0` | 弹丸数；`0` = 沿用枪默认，`>1` = 霰弹多弹丸 |
| `ballisticCoefficient` | float | `0.3` | 弹道系数，越大越「耐」远距离：决定优势射程外的伤害衰减、以及飞行中速度衰减的快慢。详见 [弹道与距离衰减](#弹道与距离衰减) |

### 弹道与距离衰减

弹药的 `ballisticCoefficient`（弹道系数 BC，越大越「耐」远距离）驱动两套相互独立、均可在配置中调节或关闭的机制：

- **伤害随距离衰减**：在枪的**优势射程 (effective range) 内**打满伤害；超出后按倒数曲线衰减：`伤害 = 基础伤害 / (1 + (y / (BC × x)) × 超出射程的格数)`，其中 `x = ballistics.ballisticCoefficientScale`（默认 2000）、`y = ballistics.rangeDecayRate`（默认 1.25）。提高 `x` 或降低 `y` → 衰减更慢（远距离保留更多伤害）；`y = 0` 完全关闭超程伤害衰减。
- **飞行速度衰减**（`ballistics.enableSpeedDecay`，默认开）：子弹飞行中逐渐减速，速度曲线只由 BC 决定、与初速无关：`速度% = 1 - (k / BC) × 已飞行格数`（`k = ballistics.speedDecayScale`，默认 0.00055）。BC 越大减速越慢。为避免低速高抛弹（如 RPG）中途消失，开启速度衰减时会按初速反比延长子弹寿命（由 `speedDecayLifeRefSpeed` / `speedDecayLifeMaxMult` 控制）。

### 方式 B：口径定义文件

为口径提供展示名（用于 Tooltip），放在 `data/<你的命名空间>/calibers/<口径 id>.json`：

```json
{ "name": ".30-06 Springfield" }
```

### 方式 C：在你自己的枪数据里声明口径 / 微调伤害

在你的枪 index JSON（`data/<ns>/index/gun/<枪>.json`）里加入（Tier 2）：

```json
{
  "calibers": ["tacz_caliber_ammo:5_56x45"],
  "flatDamage": 0,
  "percentDamage": 0
}
```

- `calibers`：这把枪接受的口径列表。
- `flatDamage` / `percentDamage`：在弹药伤害之上叠加的固定 / 百分比修正（可选）。

> **注意：本方式仅适用于你自己新增、且由你完整定义的枪。** TacZ 加载枪 index 时同 id 是「整份覆盖」而非「字段合并」，
> 所以**不要**用本方式给 TacZ 原版枪或别人枪包里的枪加字段——那会用你这份残缺 JSON 整个替换掉原枪定义而破坏它。
> 要给「已存在的枪」（含 TacZ 原版枪）叠加口径 / 伤害修正，请用下面的**方式 D**。

### 方式 D：modify_gun_caliber 数据包（推荐，不覆写枪定义）

独立数据包，可给**任意已存在的枪**（含 TacZ 原版枪）叠加口径与伤害修正，而**不触碰**其原始定义。
放在 `data/<你的命名空间>/modify_gun_caliber/任意名.json`：

```json
{
  "priority": 0,
  "guns": {
    "tacz:ak47": ["tacz_caliber_ammo:7_62x39"],
    "tacz:m4a1": ["tacz_caliber_ammo:5_56x45"]
  }
}
```

每个枪的值有两种写法：

- **数组 / 字符串**（如上）：仅覆盖该枪接受的口径（Tier 1）。
- **对象**：可选 `calibers`（覆盖口径）+ 可选 `flatDamage` / `percentDamage`（叠加伤害修正）。
  可以只配伤害修正而不改口径。例如给 **ak47 配 +0.5 固定伤害、+5% 伤害**：

  ```json
  {
    "priority": 0,
    "guns": {
      "tacz:ak47": { "flatDamage": 0.5, "percentDamage": 0.05 }
    }
  }
  ```

  最终伤害 = `弹药基础伤害 × (1 + percentDamage) + flatDamage`，上例即 `基础 × 1.05 + 0.5`。

- 跨多个文件对同一把枪冲突时，`priority` 高者胜；同级则后加载者覆盖并给出警告。

> **生效前提**：伤害修正只作用于「已配置口径档的弹药」。若该枪打出的是未适配口径的弹药（无 `AmmoProfile`），
> 则保留 TacZ 原伤害、不套用 flat / percent。本项目内置各口径的弹药均已配档。

### 方式 E：制枪台配方

让你的弹种可在 TacZ 制枪台合成，放在 `data/<ns>/recipes/ammo/<口径>/<型号>.json`：

```json
{
  "type": "tacz:gun_smith_table_crafting",
  "materials": [
    { "count": 16, "item": { "tag": "forge:ingots/copper" } },
    { "count": 2,  "item": { "tag": "forge:gunpowder" } }
  ],
  "result": {
    "type": "ammo",
    "count": 45,
    "group": "pd_cartridges",
    "id": "tacz_caliber_ammo:7_62x25/m995"
  }
}
```

- `result.id` 指向要产出的弹种（`<命名空间>:<口径>/<型号>`）。
- `result.group` 决定在制枪台的分组页签（本项目约定：手枪/PDW → `pd_cartridges`，步枪 → `ifp_rifle_cartridges`，霰弹 → `shotgun_shells`，榴弹 → `explosives`）。
- 本项目内置配方的经验公式：`铜 = 基础 + round(穿甲/6)`；`穿甲 ≥ 40` 额外加 `round((穿甲-30)/6)` 个铁粒——**穿甲越高越贵**。

---

## 弹药效果与脚本 (Effects)

弹药除了数值，还能带「命中 / 触发效果」——从**声明式**的爆炸 / 点燃 / 击退，到用 **Lua 脚本**写任意自定义效果。
完整参考：`docs/ammo-effects.md`（声明式）与 `docs/ammo-effect-scripting.md`（Lua）。

> 总开关与上限在 `config/tacz_caliber_ammo-common.toml` 的 `[ammo_effects]` 段：
> `enableAmmoEffects`（默认 true）、`maxExplosionRadius`、`maxEffectSeconds`。

### 声明式效果（改数据即可）

在弹药 index JSON 里加可选 `effects` 子块，三个子块都可选，省略即保留 TacZ 原生行为：

```json
"effects": {
  "explosion": { "enabled": true, "damage": 6, "radius": 3, "knockback": true, "destroyBlock": false, "delaySeconds": 0 },
  "ignite":    { "entity": true, "block": false, "entitySeconds": 5 },
  "knockback": 1.5
}
```

| 子块 | 字段 | 说明 |
| --- | --- | --- |
| `explosion` | enabled / damage / radius / knockback / destroyBlock / delaySeconds | 命中爆炸；`delaySeconds` 为引信延迟（0 = 命中即炸），半径受 `maxExplosionRadius` 上限 |
| `ignite` | entity / block / entitySeconds | 点燃命中的实体 / 方块 |
| `knockback` | float | 额外击退强度 |

> `ignite` / `explosion` 还受 TacZ 自身 `AmmoConfig` 全局开关约束——TacZ 那边关了这边也不生效。

### Lua 脚本效果（写任意逻辑）

想做「中毒弹 / 闪电弹 / 吸血弹 / 曳光弹」这类 TacZ 没有的效果？用 Lua 脚本，和 TacZ 本体写枪械脚本一样的体验。

**1. 绑定**——在弹药的 `effects` 里加 `script`：

```json
"effects": { "script": "tacz_caliber_ammo:incendiary" }
```

- 只写名字（无命名空间）时默认命名空间 `tacz_caliber_ammo`。
- 脚本文件放 `data/<命名空间>/ammo_effect_scripts/<名字>.lua`。
- 随数据包 reload 生效（`/reload` 或重进世界）。

**2. 脚本结构**——每个 `.lua` 返回一张表，表里定义「钩子函数」，到时机会被自动调用，参数是 `api`；只需定义你要用的钩子：

```lua
local M = {}

function M.on_hit_entity(api)
    api:ignite(5)
end

return M
```

**3. 钩子**（全部服务端调用，弹种 id 由子弹精确取得）：

| 钩子 | 何时 | 有目标 | 备注 |
| --- | --- | --- | --- |
| `on_fire` | 每发子弹生成时 | 否 | 霰弹按每颗弹丸各调一次 |
| `on_bullet_tick` | 子弹飞行每 tick | 否 | 高频，重活请自行节流 |
| `on_hit_entity` | 命中实体 | 是 | |
| `on_hit_block` | 命中方块 | 否 | 有命中坐标 |
| `on_kill` | 击杀实体 | 是 | 目标 = 被击杀者 |

**4. api 助手**（都有空值保护，无目标 / 射手时自动无效）：

- 查询：`getAmmoId()` `getHook()` `hasTarget()` `hasShooter()` `getX()/getY()/getZ()` `getTargetHealth()` `getAge()`（子弹已飞行 tick）
- 作用于目标：`ignite(sec)` `addEffect(id, ticks, amp)` `damageTarget(n)` `knockback(s)` `pull(s)`
- 作用于射手：`healShooter(n)`
- 范围类（**会波及命中点附近实体，含射手 / 玩家自己**）：`explode(radius, fire, destroyBlock)` `strikeLightning()`
- 表现 / 调试：`particle(id, count, spread)` `sound(id, vol, pitch)` `log(msg)`

**5. 沙箱与安全**：脚本运行在无 `io`/`os` 的受限 luaj 沙箱；所有效果服务端结算；脚本任何报错（含语法错、空值、栈溢出）都只记 warn、**绝不崩游戏**（日志搜 `effect script ... failed`）。

### 脚本示例

**燃烧弹**（命中点燃 + 发光）：

```lua
local M = {}
function M.on_hit_entity(api)
    api:ignite(6)
    api:addEffect("minecraft:glowing", 100, 0)
end
return M
```

**毒弹**（命中中毒 II，5 秒）：

```lua
local M = {}
function M.on_hit_entity(api)
    api:addEffect("minecraft:poison", 100, 1)
end
return M
```

**爆裂弹**（命中实体或方块都小爆炸）：

```lua
local M = {}
local function boom(api) api:explode(2.0, true, false) end
M.on_hit_entity = boom
M.on_hit_block  = boom
return M
```

**吸血弹**（击杀回血 + 音效）：

```lua
local M = {}
function M.on_kill(api)
    api:healShooter(4.0)
    api:sound("minecraft:entity.player.levelup", 0.6, 1.4)
end
return M
```

**减速弹**（命中缓慢 + 轻微拉拽）：

```lua
local M = {}
function M.on_hit_entity(api)
    api:addEffect("minecraft:slowness", 60, 1)
    api:pull(0.3)
end
return M
```

**曳光火花**（飞行途中每 tick 火焰粒子）：

```lua
local M = {}
function M.on_bullet_tick(api)
    api:particle("minecraft:flame", 1, 0.01)
end
return M
```

> 声明式与脚本可**同时**用（同一 `effects` 里既有 `explosion` 又有 `script`）。
> 本 mod 自带 `incendiary` / `poison` / `explosive` / `vampire` / `tracer_spark` 五个示例脚本，写进 `effects.script` 即用。

### KubeJS 事件效果（用 JS，不写 Lua）

习惯 KubeJS 的话可以完全绕开 Lua。**本项目本身不额外新增事件**——它复用 TacZ 的枪械事件（TacZ 已把这些桥接到 KubeJS 的 `TimelessGunEvents` 事件组），你在事件里判断子弹弹种是不是本项目弹药（`ammoId` 命名空间 = `tacz_caliber_ammo`），再做任意效果。凡是能拿到 `EntityKineticBullet` 的 TacZ 事件都可用。

放到 `kubejs/server_scripts/`（效果服务端结算）：

```js
// 命中实体：被 7.62x51 M993 穿甲弹打中的目标附加凋零
TimelessGunEvents.entityHurtByGunPost(event => {
  let e = event.getForgeEvent()
  let bullet = e.getBullet()
  if (!bullet) return
  if (bullet.getAmmoId().toString() == 'tacz_caliber_ammo:7_62x51/m993') {
    let target = e.getHurtEntity()
    if (target) target.potionEffects.add('minecraft:wither', 100, 1)
  }
})

// 击杀：本项目任意弹药击杀时（按命名空间整包匹配）给被击杀者发光标记
TimelessGunEvents.entityKillByGun(event => {
  let e = event.getForgeEvent()
  let bullet = e.getBullet()
  if (bullet && bullet.getAmmoId().getNamespace() == 'tacz_caliber_ammo') {
    let dead = e.getKilledEntity()
    if (dead) dead.potionEffects.add('minecraft:glowing', 60, 0)
  }
})

// 命中方块（server 类事件）：本项目弹药落点处理
TimelessGunEvents.ammoHitBlock(event => {
  let e = event.getForgeEvent()
  let bullet = e.getAmmo()
  if (bullet && bullet.getAmmoId().getNamespace() == 'tacz_caliber_ammo') {
    let pos = e.getHitResult().getLocation() // 命中点 Vec3(x, y, z)
    // 你的逻辑：用 bullet.level() + pos 生成粒子 / 方块等
  }
})
```

要点：

- 事件组是 **`TimelessGunEvents`**（TacZ 提供，不是本项目的）；common 事件还有 `entityHurtByGunPre`（可 `event.cancel()`）、`gunShoot`、`gunFire`、`gunReload` 等，server 事件有 `ammoHitBlock`。
- `event.getForgeEvent()` 拿原始 Forge 事件；命中 / 击杀用 `.getBullet()`、命中方块用 `.getAmmo()`，都得到 `EntityKineticBullet`。
- 认弹种：精确到某发用 `bullet.getAmmoId().toString() == 'tacz_caliber_ammo:口径/型号'`；整包用 `bullet.getAmmoId().getNamespace() == 'tacz_caliber_ammo'`。
- 需装 KubeJS（1.20.1 Forge 硬前置 Rhino + Architectury API）。

**Lua vs KubeJS**：想跟弹药数据一起分发、按弹种绑定、走本项目沙箱兜底，用 **Lua**（上一节）；想用 KubeJS 生态、跨 mod 联动、事件里拿枪与射手全套上下文，用 **KubeJS**。

---

## 给模组开发者（如何兼容本项目）

此次结构调整保留模组 ID、存档键与资源命名空间。引用 Java 类的联动或脚本需要更新包名并重新编译或加载。

| 原包名（省略 `com.tacz_caliber_ammo.`） | 新包名 |
|---|---|
| `caliber` | `core.caliber` |
| `compat.api` | `api.compat` |
| `event.BulletCreatedEvent` | `api.event.BulletCreatedEvent` |
| `reload` | `core.reload` |

### 只读 API：`CaliberManager`

`com.tacz_caliber_ammo.core.caliber.CaliberManager` 是查询口径数据的静态门面，全部为线程安全的只读方法：

```java
// 一把枪接受的口径集合（走上文四级解析链；无则返回 { tacz_caliber_ammo:none }）
Set<ResourceLocation> getGunCalibers(ResourceLocation gunId);

// 一种弹药所属的口径（弹药 caliber 字段 → 原生映射 → none）
ResourceLocation getAmmoCaliber(ResourceLocation ammoId);

// 弹药的完整弹道档；未配置返回 null（调用方应回退到枪的 bulletData）
@Nullable AmmoProfile getAmmoProfile(ResourceLocation ammoId);

// 枪的伤害修正（优先 modify_gun_caliber 对象形式，其次枪 index 字段）；未配置返回 null
@Nullable GunDamageModifier getGunModifier(ResourceLocation gunId);

// 口径定义（展示名）；未定义时回退为「以 id 路径为名」
Caliber getCaliber(ResourceLocation caliberId);

// 某口径下的全部弹种 id（按 id 排序，稳定轮询）
List<ResourceLocation> getAmmosForCaliber(ResourceLocation caliberId);
```

数据模型（均为不可变 `record`）：

```java
record AmmoProfile(ResourceLocation caliber, float baseDamage, float armorIgnore,
                   float headShotMultiplier, int pierce,
                   float recoilModifier, float accuracyModifier, float speed, int pelletCount);

record GunDamageModifier(Set<ResourceLocation> calibers, float flatDamage, float percentDamage);

record Caliber(ResourceLocation id, String name);
```

### 数据加载时机

- 弹药 / 枪的字段：由 `CommonDataManagerMixin` 在 **TacZ 数据 reload 的末尾**灌入 `CaliberManager`。
- 口径定义、`modify_gun_caliber`：各自通过 Forge `AddReloadListenerEvent` 挂 `SimpleJsonResourceReloadListener`，随**服务端数据 reload**刷新。

因此请在**世界加载 / 数据包 reload 之后**再查询这些 API；过早（如 mod 构造期）查询会得到空数据。

### 通过数据包集成（免代码）

上文「给枪包开发者」的全部方式（弹药字段 / 口径定义 / `modify_gun_caliber` / 配方）对模组同样适用——
把这些 JSON 放进你 mod 的 `resources/data/...` 即可，无需编译期依赖本项目。

### Mixin 冲突提示

本 mod 通过 Mixin 挂接以下 TacZ / MC 类。如果你的 mod 也修改它们，请留意兼容：

| 目标 | 用途 |
| --- | --- |
| `AbstractGunItem` | 弹药包判定和扩容弹匣更换 |
| `GunAmmoUnloadHelper` | 按官方本次退弹数量拆分混装序列，分弹种回填 |
| `GunHudOverlay` | 缓存更新时加入弹药包计数 |
| `AmmoItem` / `AmmoBoxItem`（DataAccessor） | 覆盖「弹药是否匹配该枪」的判定，改为按口径匹配 |
| `CommonDataManager` | 在数据 reload 末尾抽取弹药/枪字段灌入 `CaliberManager` |
| `EntityKineticBullet` | 按弹种应用伤害 / 护甲穿透 / 爆头，及霰弹多弹丸伤害 |
| `ModernKineticGunScriptAPI` | 逐发发射的初速 / 精度 / 弹丸数，及混装换弹逻辑 |
| `CameraSetupEvent`（客户端） | 按弹种缩放开火后坐力 |
| `ClientGunTooltip`（客户端） | 弹匣 / 弹药 Tooltip 展示 |

> 针对 TacZ 类的 Mixin 使用 `remap = false`；从 Minecraft 继承的方法按需逐注解 `remap = true`。

---

## 构建与数据生成

Gradle 9.5 使用 JDK 25 启动，编译工具链分别为 Java 17 和 21。请先阅读 [开发规范](CONVENTIONS.md) 和 [模块结构](ARCHITECTURE.md)。网络协议已更新为 `3`，请同时更新客户端和服务端。

```powershell
# 构建两个发布版本（含架构与退弹序列测试）
.\gradlew.bat :1.20.1-forge:build
.\gradlew.bat :1.21.1-neoforge:build

# 生成内置数据包（口径 / 弹药 index / 配方，源数据为 docs/tarkov_ammo_stats.csv）
.\gradlew.bat :1.20.1-forge:runData
.\gradlew.bat :1.21.1-neoforge:runData

# 本地起服 / 起客户端冒烟测试
.\gradlew.bat :1.20.1-forge:runServer
.\gradlew.bat :1.20.1-forge:runClient
.\gradlew.bat :1.21.1-neoforge:runServer
.\gradlew.bat :1.21.1-neoforge:runClient

# Forge 1.20.1：额外加载 Arcana 及其运行库，验证可选兼容层
.\gradlew.bat :1.20.1-forge:runServer -PwithArcana=true
.\gradlew.bat :1.20.1-forge:runClient -PwithArcana=true
```

`withArcana` 默认关闭，仅对 Forge 1.20.1 的 `runClient` / `runServer` 生效；普通开发运行、构建、
数据生成和 NeoForge 节点均不会附带 Arcana。该模式会从 Arcana hybrid 发布包中准备开发环境所需的
bootstrap、经 Loom 重映射的内层模组及 Jar-in-Jar 运行库，产物只用于本地测试，不会写入发布依赖。

内置内容由 `datagen/CaliberAmmoDataProvider` 从 `docs/tarkov_ammo_stats.csv` 全量生成：

- Forge 1.20.1：`versions/1.20.1-forge/src/generated/resources`（`recipes/`、`forge:` 标签、NBT 工作台图标）。
- NeoForge 1.21.1：`versions/1.21.1-neoforge/src/generated/resources`（`recipe/`、`c:` 标签、Data Components 工作台图标）。

Forge 使用 `run/1.20.1-forge/`，NeoForge 使用 `run/1.21.1-neoforge/`。两端分别保存开发世界和配置。

---

## 用 AI Agent 与 Skills 高效开发

本项目在 `skills/` 目录下自带了几个**领域技能 (skill)**，专为支持 skill 的 AI 编码助手（如 GitHub Copilot 的 agent 模式）准备。它们把「本项目特有的机制、数据格式、命令、坑」浓缩成可被 AI 自动检索的知识，让你用自然语言就能高效改动，而不必让 AI 从零猜代码。

### 什么是 skill

每个 skill 是一个 `skills/<名字>/SKILL.md`，由两部分组成：

- **YAML frontmatter**：`name` + `description`。`description` 写明「什么时候该用这个 skill」（触发场景）——AI agent 据此自动判断是否加载它。
- **正文**：该主题的机制说明、数据 schema、操作步骤、命令片段、常见坑。

当你的请求命中某个 skill 的触发场景时，AI 会先读取对应 `SKILL.md` 拿到本项目的**准确**做法，再动手，而不是凭空猜。

### 内置 skill

| skill | 用于 | 触发示例 |
| --- | --- | --- |
| `tacz-caliber-ammo-datapack-config` | 配置口径、弹药弹道档（伤害 / 穿甲 / 爆头 / 后坐力 / 精度 / 初速 / 弹丸数）、枪的伤害修正、命中效果（爆炸 / 点燃 / 击退）、`none` / `universal` 特殊口径 | 「给 M4 加个新口径」「把这发弹的穿甲调到 0.5」「注册一发万用弹」 |
| `tacz-caliber-ammo-slot-texture` | 给某口径的各弹种加自定义**物品栏图标贴图**，并可关闭图标上的程序化代号叠加 | 「给 5.56 的弹种换成我这套子弹贴图」 |

### 怎么用

1. 用一个支持 skill 的 AI 编码助手打开本仓库；
2. 用自然语言描述你要做的事（参考上表「触发示例」）；
3. AI 会自动读取匹配的 `SKILL.md`，按本项目的真实机制帮你改数据 / 代码 / 贴图，并用 `runData`、编译等命令验证。

> 更底层的设计与参考文档在 `docs/`（弹药效果、口径列表、EFT→TacZ 映射、设计与任务分解等）。**skill 讲「怎么做」，`docs/` 讲「为什么这么设计」。**

---

## 许可

All Rights Reserved · 作者：Tonywww
