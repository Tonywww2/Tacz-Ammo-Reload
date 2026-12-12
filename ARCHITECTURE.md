# TCA 模块结构

## 1. 入口与数据流

platform.ModEntrypoint 绑定加载器事件，TaczCaliberAmmo.init 按 Core、Content、Compat 的次序初始化。ModInfo 提供模组 ID、日志与资源标识。Content.gather 登记内置数据生成器。服务端在登录和数据包重载后通过协议 3 同步口径快照。

## 2. 分层

src/test/resources/architecture/layers.txt 是层次表。基础设施提供存储键和通用适配。框架包括 core.caliber、core.compat、core.reload、core.effect 与 api。内容模块 ammo 和 pouch 相互独立。入口、可选联动、事件与注入点完成接线。架构测试检查依赖方向、入口隔离、客户端引用、平台差异、数据生成隔离与目录布局。

## 3. 官方退弹

官方按键和脚本通过 GunAmmoUnloadHelper 计算本次弹匣数量、是否处理膛内弹和返还策略。没有跟踪记录时沿用官方结算。有记录时，UnloadPlan 按队首拆分当前模式的序列。实际物品在全部弹种通过索引校验后才扣除。每个弹种调用官方 returnToAmmoBoxes，剩余物品回到背包或掉落。虚拟、无限和燃料分支由官方处理。

换扩容弹匣经 dropAllAmmo 只处理弹匣。其他配件不用额外强制退弹。同一物品上各模式仍按 ModeKey 独立保存，不改动存档键。

## 4. 验收

- 空仓、仅膛内弹、部分退弹、全部退弹和连续两次退弹。检查实际数、序列顺序和物品总数。
- 验证混装、弹药箱未满或已满、背包已满、弹种定义缺失、创造、虚拟备弹和燃料类型。
- 验证未安装 Arcana 及可选兼容环境中的主模式和备用模式。切换模式后退弹不应修改另一套记录。
- 检查常规配件和扩容弹匣更换、弹药包 HUD 计数、服务器登录、/reload 和脚本指定退弹数量。
