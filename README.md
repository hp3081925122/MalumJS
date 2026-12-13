# MalumJS

Minecraft 1.20.1 · Forge · Malum 1.6.7 · KubeJS 6

安装灵灾、KubeJS 及它们的前置。以下示例按需复制到 `kubejs/server_scripts/malum.js`，使用 `/reload` 重载。示例会改变玩法，附属自身不预装任何规则。

## 配方

使用灵灾原有配方类型。精魂写成 `{type: 'arcane', count: 2}`，省略数量时默认为 1。常用原生类型有 sacred、wicked、arcane、eldritch、aerial、aqueous、earthen、infernal。脚本注册的精魂同样使用短名。带数量的材料支持物品和标签。

```js
ServerEvents.recipes(event => {
    const m = event.recipes.malum

    // 产物、主材料、精魂、附加材料、是否继承主材料的物品数据
    m.spirit_infusion('minecraft:diamond', '2x minecraft:coal',
        [{type: 'arcane', count: 4}, {type: 'earthen', count: 2}],
        ['2x #forge:ingots/gold', 'minecraft:amethyst_shard'], false)
        .id('kubejs:malum/diamond')

    // 产物、输入、精魂、耗时（刻）、耐久消耗
    m.spirit_focusing('2x minecraft:quartz', 'malum:iron_impetus',
        [{type: 'earthen', count: 2}], 600, 1)
        .id('kubejs:malum/quartz')

    // 待修复物品列表、修复材料、精魂、耐久比例，末尾可追加物品路径和命名空间正则
    m.spirit_repair(['minecraft:diamond_pickaxe'], 'minecraft:diamond',
        [{type: 'arcane', count: 4}], 0.5)
        .id('kubejs:malum/pickaxe')

    // 产物、主材料、副材料
    m.runeworking('minecraft:emerald', 'malum:tainted_rock_tablet', '4x malum:sacred_spirit')
        .id('kubejs:malum/emerald')

    // 产物、输入，释缚仪式还可追加分组名
    m.spirit_transmutation('minecraft:calcite', 'minecraft:diorite')
        .id('kubejs:malum/calcite')
    m.favor_of_the_void('minecraft:echo_shard', 'minecraft:amethyst_shard')
        .id('kubejs:malum/echo_shard')

    // 产物、原料、经验、耗时（刻），产物也可写成带数量的标签
    m.node_smelting('3x minecraft:iron_nugget', 'minecraft:iron_horse_armor', 0.25, 200)
        .id('kubejs:malum/iron_smelting')
    m.node_blasting('3x #forge:nuggets/iron', 'minecraft:iron_horse_armor', 0.25, 100)
        .id('kubejs:malum/iron_blasting')
})
```

精魂灌注的附加材料默认为空，继承物品数据默认开启。精魂修复可用空列表配合正则筛选，例如 `[], 'minecraft:iron_ingot', [{type: 'earthen'}], 0.25, 'iron_.+', 'minecraft'`。同一输入存在多个配方时应先按原配方 ID 移除冲突项。

## 生物掉落

`entity` 覆盖，`append` 追加，`remove` 禁用。三者均支持实体 ID、实体类型标签（如 `#minecraft:skeletons`）和模组选择器（如 `@minecraft`）。按脚本顺序生效。追加只继承已显式配置的数据，未配置的生物不会把死亡时动态推算的默认精魂合并进来。

```js
MalumEvents.spiritDrops(event => {
    event.entity('minecraft:zombie').primary('wicked')
        .spirit('wicked', 3).spirit('earthen', 2)
    event.append('#minecraft:skeletons').spirit('arcane', 1)
    event.remove('minecraft:chicken')
})

MalumEvents.reaping(event => {
    // 物品、概率、最小数量、最大数量
    event.entity('minecraft:creeper').drop('minecraft:gunpowder', 0.5, 2, 5)
    event.append('minecraft:zombie').drop('minecraft:iron_nugget', 0.2, 1, 3)
    event.remove('minecraft:phantom')
})
```

未指定主精魂时，新增规则以第一种精魂为主。可链式调用 `.spiritItem('minecraft:rotten_flesh')` 指定承载精魂的掉落物，目标生物需要实际掉落该物品。禁用精魂会一并阻止默认回退。隐秘收割概率范围为 0 到 1。

## 恶念转化与仪式材料

```js
MalumEvents.malignantConversion(event => {
    event.convert('minecraft:generic.armor')
        .consumption(0.5).ignoreBaseValue(true)
        .target('minecraft:generic.attack_damage', 0.1)
        .target('minecraft:generic.max_health', 0.2)
})

MalumEvents.ritualRecipes(event => {
    event.set('malum:cthonic_exchange', '2x minecraft:raw_gold_block',
        ['4x minecraft:gold_ingot', 'minecraft:blaze_powder'])
})
```

转化按来源属性覆盖，可用 `event.remove('minecraft:generic.armor')` 删除。仪式只能替换已有仪式的主材料与附加材料，不能借此创建新效果。四个数据事件修改服务端加载结果。精魂和隐秘收割的展示联动见文末。


## 0.2.0 游戏事件

以下事件在服务端脚本中注册。示例彼此独立，按需选用。本节中只有 `beforeSpiritHarvest` 支持 `cancel()`。

### 灵魂与收割

```js
MalumEvents.beforeSpiritHarvest(event => {
    // 取消本次精魂收割，不影响普通战利品和独立的隐秘收割
    if (event.target.type == 'minecraft:bat') event.cancel()
})

MalumEvents.spiritHarvest(event => {
    if (event.target.type == 'minecraft:zombie') {
        event.multiply('wicked', 2)
        event.add('earthen', 1)
    }
})

MalumEvents.spiritCollected(event => {
    if (event.entity.isPlayer() && Malum.getSpiritType(event.item) == 'sacred') {
        Malum.addSoulWard(event.entity, 0.5)
    }
})

MalumEvents.soulExposed(event => {
    // 每次刷新暴露时间都会触发，同一次攻击可能刷新多次
    if (event.entity.type == 'minecraft:warden') {
        event.entity.potionEffects.add('minecraft:glowing', 40, 0)
    }
})

MalumEvents.reapingDrop(event => {
    if (event.target.type == 'minecraft:zombie') {
        event.setItem(Item.of('minecraft:iron_nugget', 2))
    }
})
```

- 收割前、收割结果和隐秘收割都提供 `level`、`target`、`attacker`。没有攻击者时 `attacker` 为 null。收割前还提供 `weapon` 快照，在本次收割加成和耐久消耗之前触发。
- `spiritHarvest` 只对已有非空精魂列表触发，此时加成已结算。用 `count(type)`、`getSpiritCount()`、`getSpirits()` 查询。用 `remove(type)`、`clear()` 删除，`multiply(type, factor)` 对同类精魂总数乘倍率并四舍五入。读取的物品列表是快照。清空结果不会返还已消耗的耐久。
- `spiritCollected` 在灵灾处理拾取、向精魂袋或背包放入物品前触发，`item` 是快照。普通物品实体的原版拾取不经过此事件。
- `soulExposed` 回调里不要对同一个实体再次调用 `Malum.exposeSoul`，以免递归。
- `reapingDrop` 对每个通过概率判定的隐秘收割物品组触发，`getItem()` 读取物品，`setItem(stack)` 替换为非空物品。

### 灵魂护盾

```js
MalumEvents.soulWardDamage(event => {
    // 让护盾多吸收一点伤害
    event.setAbsorbed(event.getAbsorbed() + 1)
})

MalumEvents.soulWardBreak(event => {
    event.player.potionEffects.add('minecraft:resistance', 100, 0)
})

MalumEvents.soulWardRestore(event => {
    if (event.ward >= event.capacity) event.player.tell('灵魂护盾已充满')
})
```

三个事件都有 `player`、`ward`、`capacity`。受击时还可读取 `source` 和 `damage`。修改的吸收量限制在 0 到本次伤害之间，护盾消耗由灵灾的完整度属性和饰品逻辑结算。破盾事件只对应受击耗尽，恢复事件对应灵灾的恢复流程。直接用工具类增减数值不会触发这两个事件。

### 精魂灌注

```js
MalumEvents.infusionStart(event => {
    console.info('Infusion started: ' + event.recipeId)
})

MalumEvents.infusionComplete(event => {
    console.info('Infusion completed: ' + event.output.id)
})
```

祭坛选中配方、切换配方或连续合成开始下一轮时触发开始事件。祭坛重新加载后可能重新选中配方，不能用开始事件发放一次性奖励。完成事件在灵灾执行完合成后触发。两者提供 `level`、`pos`、`recipeId`、`input`、`output`，物品为快照，不会修改实际配方或产物。自动化合成也会触发，不假定存在操作者。

### 全局工具类

| 调用 | 作用 |
| --- | --- |
| `Malum.getSoulWard(player)`、`Malum.getMaxSoulWard(player)` | 当前护盾和容量 |
| `Malum.setSoulWard(player, amount)`、`Malum.addSoulWard(player, delta)` | 限制在 0 和容量之间并同步，返回实际值 |
| `Malum.exposeSoul(entity)`、`Malum.getExposureTicks(entity)` | 触发灵魂暴露、获取剩余刻数 |
| `Malum.getSpirits(entity)` | 查询基础掉落，未计算收割加成 |
| `Malum.isSpirit(stack)`、`Malum.getSpiritType(stack)` | 判断是否为精魂、读取类型，非精魂返回空字符串 |
| `Malum.getSpiritColor(type)` | 获取精魂主色的 RGB 整数 |
| `Malum.spirit(type, count)` | 构造精魂物品栈 |
| `Malum.spawnSpirit(level, pos, type, count, collector)` | 在三维坐标处生成精魂，最后一个参数可省略。可传入 `player.position()` 作为坐标 |

修改操作在服务端执行。灵灾逐个生成精魂实体，避免每刻大量调用。单次生成和收割追加最多 256 个，倍率结算后的该类精魂最多 256 个，超出时报告脚本错误。已有静态掉落不受此限制。


## 0.3.0 注册镰刀、符文和饰品

这一节的示例放在 `kubejs/startup_scripts/malum_equipment.js`，客户端和服务端都要安装相同的注册脚本。改完物品、属性或回调后完全重启。前面的配方和游戏事件仍放在 `server_scripts`。

```js
StartupEvents.registry('item', event => {
    event.create('harvest_scythe', 'malum:scythe')
        .displayName('丰收之镰')
        .texture('malum:item/crude_scythe')
        .tier('diamond')
        .attackDamageBaseline(3)
        .speedBaseline(-3.1)
        .maxDamage(1800)
        .spiritBonus(1)
        .onSpiritHarvest(ctx => {
            if (ctx.target.type == 'minecraft:zombie') ctx.event.add('wicked', 1)
        })

    event.create('rune_of_recovery', 'malum:rune')
        .displayName('复苏符文')
        .texture('malum:item/runes/rune_of_aliment_cleansing')
        .spirit('sacred')
        .onKill(ctx => ctx.entity.heal(1))

    event.create('ring_of_echoes', 'malum:ring')
        .displayName('回响指环')
        .texture('malum:item/ring_of_echoing_arcana')
        .equipSound('gilded')
        .modifyAttribute('malum:soul_ward_capacity', 'kubejs:echo_capacity', 2, 'addition')
        .onSpiritCollected(ctx => {
            if (ctx.entity.isPlayer()) Malum.addSoulWard(ctx.entity, 0.5)
        })

    event.create('ward_pendant', 'malum:necklace')
        .displayName('守护吊坠')
        .texture('malum:item/necklace_of_the_mystic_mirror')
        .onSoulWardBreak(ctx => ctx.entity.potionEffects.add('minecraft:resistance', 60, 0))

    event.create('moss_belt', 'malum:belt')
        .displayName('苔藓腰带')
        .texture('malum:item/belt_of_the_prospector')
        .onTick(100, ctx => {
            if (ctx.entity.isInWater()) ctx.entity.heal(0.5)
        })

    event.create('twilight_brooch', 'malum:brooch')
        .displayName('暮光胸针')
        .texture('minecraft:item/amethyst_shard')
        .onEquip(ctx => ctx.entity.potionEffects.add('minecraft:night_vision', 400, 0))

    event.create('arcane_charm', 'malum:charm')
        .displayName('奥术护符')
        .texture('minecraft:item/echo_shard')
        .onSpiritHarvest(ctx => {
            if (ctx.event.count('arcane') > 0) ctx.event.add('arcane', 1)
        })
})
```

### 装备规则

- 镰刀继承灵灾镰刀，加入 `malum:scythe` 和 `malum:magic_capable_weapon`。灵灾通过前者纳入灵魂收割武器。投掷仍需原模组的对应附魔。基础伤害默认 3，叠加材料伤害，攻速修饰值默认 -3.2。先设 `tier`，再按需使用 `attackDamageBonus` 覆盖材料加成。`spiritBonus` 通过主手的精魂掠夺属性生效，离手后以实际属性为准。
- 其余六类自动加入同名 Curios 物品标签。可用槽位和数量取决于整合包的 Curios 配置。符文用 `spirit` 指定灵灾原生粒子的精魂类型，默认 arcane。其他饰品可用 `equipSound` 选择 cloth、ornate、gilded、alchemical、rotten、metallic、rune、void。
- `modifyAttribute` 使用 KubeJS 的修饰符标识规则。不同加成需要不同标识，同一标识的属性修饰符不会重复叠加。多个已佩戴的饰品分别触发回调，装饰槽不参与。
- 回调在服务端运行。每种装备的同名回调重复设置时保留最后一个。周期回调按实体存活刻数取模，尽量避免每刻执行大范围查询。

### 装备回调

所有回调的 `ctx.entity` 是装备持有者或佩戴者，`ctx.stack` 是装备，饰品还提供 `ctx.slot`。收割、拾取、护盾回调中的 `ctx.event` 使用上一节的事件接口，先执行装备回调，再执行全局事件。

| 回调 | 可用装备 | 触发时机与额外字段 |
| --- | --- | --- |
| `onAttack` | 全部 | 造成伤害时，`target` 是受击者，`source` 和 `damage` 是本次伤害信息 |
| `onKill` | 全部 | 击杀时提供 `target` 和 `source`，镰刀支持直接攻击与投掷命中 |
| `onSpiritHarvest` | 全部 | 有攻击者且结算出精魂后，`target` 为被收割者，可用 `event` 修改精魂列表 |
| `onEquip`、`onUnequip` | 符文与饰品 | Curios 装入、取下 |
| `onTick(ticks, callback)` | 符文与饰品 | 每隔指定刻数触发，间隔必须为正整数 |
| `onHurt` | 符文与饰品 | 受到伤害时提供 `source`、`damage`，`target` 是攻击者，环境伤害时可能为空 |
| `onSpiritCollected` | 符文与饰品 | `event.item` 为拾取物品快照 |
| `onSoulWardDamage` | 符文与饰品 | `event.setAbsorbed(value)` 修改护盾吸收量 |
| `onSoulWardBreak`、`onSoulWardRestore` | 符文与饰品 | 破盾、恢复时可读取 `event.ward` 和 `event.capacity` |


## 0.4.0 图腾与基座仪式

两类仪式都在 `kubejs/startup_scripts/malum_rituals.js` 注册，客户端和服务端需使用同一份脚本，修改后完全重启。注册 ID 请写完整命名空间。运行效果仅由服务端执行。

### 自定义图腾

```js
MalumEvents.totemicRites(event => {
    event.create('kubejs:life_cycle')
        .spirits('sacred', 'earthen', 'aqueous')
        .radius(6, 3)
        .interval(40)
        .icon('malum:textures/vfx/rite/sacred.png')
        .natural(ctx => {
            ctx.getLivingEntities().forEach(entity => {
                if (entity.isPlayer()) entity.heal(1)
            })
        })
        .corrupted(ctx => {
            ctx.getLivingEntities().forEach(entity => {
                if (entity.isPlayer()) entity.potionEffects.add('minecraft:speed', 60, 0)
            })
        })
})
```

- 精魂自下而上排列，图腾柱朝向和木材须满足灵灾规则。上例按神圣、大地、水系的顺序放置对应精魂。重复 ID 或重复排列会记录启动错误。
- `natural` 和 `corrupted` 都要设置，分别对应普通与腐化图腾。激活时立即执行首次效果，然后每隔 `interval` 刻执行一次，默认 40 刻。加上 `.oneTime()` 可在首次执行后按灵灾原有流程停机。
- `radius(r)` 或 `radius(水平半径, 垂直半径)` 默认 4，允许 0 到 32。灵灾也用它判定同类图腾的范围冲突。范围越大、间隔越短，查询周围实体的成本越高。
- 上下文提供 `id`、`level`、`pos`、`totem`、`first` 和 `corrupted`。调用 `getLivingEntities()` 时才按作用范围查询存活实体，同一个上下文复用结果。
- 图标使用完整贴图路径，默认采用灵灾的奥术图标。名称和效果说明使用资源包语言文件。下方为 `kubejs/assets/kubejs/lang/zh_cn.json` 示例，已有文件需合并键值。

```json
{
  "kubejs.gui.rite.life_cycle": "生息仪式",
  "kubejs.gui.rite.corrupted_life_cycle": "疾行仪式",
  "malum.gui.book.entry.page.text.kubejs:life_cycle.hover": "缓慢恢复附近玩家的生命。",
  "malum.gui.book.entry.page.text.corrupt_kubejs:life_cycle.hover": "提升附近玩家的移动速度。",
  "kubejs.gui.ritual.moonwell": "月井仪式",
  "malum.gui.book.entry.page.text.kubejs:moonwell.hover": "夜间启动，为附近玩家恢复灵魂护盾。"
}
```

### 自定义基座仪式

```js
MalumEvents.rituals(event => {
    event.create('kubejs:moonwell')
        .spirit('sacred')
        .input('minecraft:echo_shard')
        .extraItem('2x minecraft:amethyst_shard')
        .extraItem('minecraft:gold_ingot')
        .canStart(ctx => ctx.level.isNight())
        .radius(6)
        .duration(1200)
        .interval(100)
        .icon('malum:textures/vfx/ritual/idle_mending.png')
        .onStart(ctx => console.info('Moonwell tier ' + ctx.tier))
        .onTick(ctx => {
            ctx.getLivingEntities().forEach(entity => {
                if (entity.isPlayer()) Malum.addSoulWard(entity, ctx.tier)
            })
        })
        .onFinish(ctx => console.info('Moonwell finished at ' + ctx.pos))
        .onInterrupt(ctx => console.info('Moonwell interrupted at ' + ctx.elapsed))
})
```

- `input` 和 `spirit` 必填，最多 8 组附加材料。灵灾先用主材料选配方，再按顺序吸收附加材料。避免与其他基座仪式使用相同或重叠的主材料，尤其要检查数据包和标签。可用 `MalumEvents.ritualRecipes` 修改已经注册的仪式材料。
- 每轮吸收材料前检查 `canStart`。条件不满足时暂停收取，已进入基座的材料不会自动退回。进入充能后不再检查此条件。已完成充能的碎片可直接恢复。
- 基座使用灵灾的原生充能。六个等级依次需要 64、256、1024、4096、16384、65536 个指定精魂。充能不足按灵灾原有规则失败。可通过 `Malum.ritualShard('kubejs:moonwell', 2)` 构造二级仪式碎片，返回物品栈。
- `duration` 默认 0，表示持续运行。正值仅计算充能成功后的运行刻数。第 1 刻触发开始，之后按间隔的整数倍触发周期效果，默认每 20 刻。最后一刻若正好达到间隔，先执行周期效果再完成。完成后基座清空本轮状态，允许下一轮合成。
- 卸载区块会暂停计时。拆除已开始充能或运行的基座会触发中断，达到等级时按灵灾规则掉落碎片。碎片保留已运行时长，恢复后继续计时，不会再次发放开始奖励。删除注册脚本会使旧碎片无法激活，已放置的仪式也无法继续。
- 上下文提供 `id`、`level`、`pos`、`plinth`、`tier`、`spirits`、`elapsed`、`duration`、`radius` 和 `getLivingEntities()`。未达到第一级时 `tier` 为 0。实体查询使用方形范围，默认半径 4，允许 0 到 32。

### 服务端监听

以下示例放入 `kubejs/server_scripts/malum_ritual_events.js`，可用 `/reload` 更新。图腾事件适用于灵灾原有和自定义图腾。基座生命周期事件适用于本附属注册的基座仪式。

```js
MalumEvents.riteActivate(event => {
    console.info('Rite activated: ' + event.id)
})

MalumEvents.riteExecute(event => {
    // 暂停腐化水系图腾的本次效果，图腾本身仍遵循原有计时
    if (String(event.id) == 'malum:aqueous_rite' && event.corrupted) event.cancel()
})

MalumEvents.ritualStart(event => {
    console.info('Ritual started: ' + event.id)
})

MalumEvents.ritualComplete(event => {
    console.info('Ritual completed: ' + event.id)
})

MalumEvents.ritualInterrupt(event => {
    console.info('Ritual interrupted: ' + event.id)
})
```


## 0.5.0 奥术全典

将以下示例放进 `kubejs/client_scripts/malum_codex.js`。灵灾在构建全典界面时读取条目，修改后重启客户端。事件会分别对主书和虚空分支触发，使用 `event.voidBook` 区分。

```js
MalumClientEvents.codex(event => {
    if (event.voidBook) return
    event.create('kubejs:field_notes')
        .position(8, 10)
        .icon('malum:sacred_spirit')
        .headlinePage('field_notes', 'field_notes.1')
        .textPage('field_notes.2')
        .infusionPage('malum:spirit_infusion/accelerating_inlay')
        .focusingPage('malum:node_focusing_iron')
        .runeworkingPage('malum:runeworking/rune_of_aliment_cleansing')
        .ritePage('malum:aqueous_rite')
        .ritualPage('malum:idle_mending', 'field_notes.3')
})
```

- 坐标是原书的网格单位，1 格为 40 像素。位置已占用、图标为空或没有有效页时跳过该条目并在客户端脚本日志中说明。可以加 `.afterUmbralCrystal()` 使用灵灾的原有解锁条件。
- 三种制作页面按配方 ID 查找，配方不存在时跳过该页。图腾页使用图腾仪式 ID，基座仪式页使用仪式 ID 和正文键。支持前一节注册的仪式。
- 以下键值合并到 `kubejs/assets/kubejs/lang/zh_cn.json`。虚空分支的条目名和描述在 `entry.` 后增加 `void.`，例如 `malum.gui.book.entry.void.kubejs.field_notes`。页面标题和正文键按示例中的参数生成。

```json
{
  "malum.gui.book.entry.kubejs.field_notes": "精魂研究笔记",
  "malum.gui.book.entry.kubejs.field_notes.description": "从精魂灌注到仪式基座",
  "malum.gui.book.entry.page.headline.field_notes": "精魂的用途",
  "malum.gui.book.entry.page.text.field_notes.1": "将精魂与主材料放上祭坛，周围的基座负责提供附加材料。",
  "malum.gui.book.entry.page.text.field_notes.2": "后面几页记录了精魂灌注、聚焦与符文制作的方法。",
  "malum.gui.book.entry.page.text.field_notes.3": "完成材料准备后，向基座提供神圣精魂以充能。"
}
```

## 原生特效

在服务端回调中使用方块坐标。下面的两行可分别放入 `MalumEvents.infusionComplete` 或图腾、基座回调中，回调参数命名为 `ctx`。

```js
Malum.effect(ctx.level, ctx.pos, 'spirit_mote_sparkles', 'arcane')
Malum.coloredEffect(ctx.level, ctx.pos, 'concentrated_rising_sparkles', 0x72E4FC, 0x8153DF)
```

| 特效 ID | 适用位置 |
| --- | --- |
| `minor_hexing_smoke`、`major_hexing_smoke`、`dripping_smoke` | 已加载区块中的方块坐标 |
| `concentrated_rising_sparkles`、`spirit_mote_sparkles`、`blighting_mist` | 已加载区块中的方块坐标 |
| `spirit_altar_crafts`、`spirit_crucible_crafts` | 对应祭坛或坩埚核心，原生渲染还需有效精魂 |
| `totem_pole_activated` | 已有精魂类型的图腾柱 |
| `ritual_plinth_begins_charging`、`ritual_plinth_failure` | 仪式基座 |

前六种可传精魂或双 RGB 色值，具体颜色表现由灵灾控制。后五种只用 `Malum.effect`。返回 true 表示调用了灵灾发包接口，未加载区块或不匹配的方块返回 false。特效只发给追踪该区块的客户端，避免在每刻循环中大量调用。

## JEI Malum 联动

客户端安装 JEI Malum 1.20.1-forge-1.3 和它原有的前置。服务端与客户端安装相同版本的 MalumJS（0.5.0 起支持同步），服务端不需要 JEI Malum。两款附属仍可分开使用。

- 加入世界和服务器重载后，JEI 的精魂收割和隐秘收割查询读取服务器最终的静态表。重新打开查询页查看新结果，断开连接后清理快照。没有同步数据时沿用 JEI Malum 本地读取方式。
- 同种精魂按实体合并数量。隐秘收割一条规则有多个候选物品时，按灵灾等概率选取的逻辑显示每种候选的概率。多条规则独立列出。
- 被脚本禁用的实体不再套用默认分类。未显式配置的实体仍沿用 JEI Malum 的推算逻辑，特殊生物可能与实战有差异。装备、附魔、攻击者和事件回调引起的临时变化不计入静态展示。
- 同步内容限制为 8 Mi 个字符，超过时记录警告并回退本地数据。只有完整接收后才替换查询索引。

## 0.6.0 自定义精魂

把下例放进 `kubejs/startup_scripts/spirits.js`。客户端和服务端需要相同的启动脚本及模组版本。新增、修改或移除精魂后需完全重启，`/reload` 只能更新掉落、配方等服务端规则。

```js
StartupEvents.registry('item', event => {
    event.create('kubejs:frost_spirit', 'malum:spirit')
        .primaryColor(0x95E6FF)
        .secondaryColor(0x455BCC)
        .totemStyle('aqueous')
        .flavour('凝结于初雪之中的回忆')
        .displayName('霜寒精魂')
})
```

物品编号必须以 `_spirit` 结尾，前面只能含小写英文字母、数字和下划线。灵灾使用去掉命名空间和后缀的短名。即使命名空间不同，两个 `frost_spirit` 也会冲突。避免占用已有精魂名称，冲突会导致注册失败。删除或改名之前先备份存档，检查已有物品、罐子、图腾和精魂微粒。

默认使用灵灾的精魂贴图，物品和粒子采用主色，粒子渐变还会使用副色。`totemStyle` 同时指定两种木材的图腾外观和发光纹理，可选 sacred、wicked、arcane、eldritch、aerial、aqueous、earthen、infernal，默认 arcane。外观不会赋予原精魂的图腾仪式。每新增一种精魂会增加两种图腾各四个朝向和一个微粒状态。

把下例放进 `kubejs/server_scripts/frost.js`，向流浪者的精魂掉落中追加霜寒精魂。

```js
MalumEvents.spiritDrops(event => {
    if (Malum.hasSpirit('frost')) {
        event.append('minecraft:stray').spirit('frost', 1)
    }
})
```

物品注册完成后可用 `Malum.spiritTypes()` 查看已注册短名，用 `Malum.spirit('frost', 2)` 获取物品堆。精魂配方参数可写为 `{type: 'frost', count: 2}`。符文、仪式及特效也使用短名。JEI Malum 的掉落同步保留自定义物品的命名空间。

### ProbeJS

可选安装 ProbeJS 6。重新生成提示后，可查看精魂构建器、装备回调、掉落、仪式、全典及 Malum 方法的中文说明。方法参数名随编译保留。精魂短名仍是字符串，运行时注册的名称可用上面的查询方法核对。

## 0.7.0 灵魂附魔、精魂效果与镰刀技能

下例可一起放进 `kubejs/startup_scripts/soul_skills.js`。双端同步后重启。先注册流光精魂和镰刀，再给这把镰刀附上流光收割，收割有精魂掉落的生物即可测试整条流程。

```js
StartupEvents.registry('item', event => {
    event.create('glimmer_spirit', 'malum:spirit')
        .primaryColor(0xFFE68A)
        .secondaryColor(0xD19239)
        .totemStyle('sacred')
        .collectionEffect('minecraft:speed', 100, 0)
        .onCollected(event => {
            if (event.entity.isPlayer()) Malum.addSoulWard(event.entity, 0.5)
        })
        .displayName('流光精魂')

    event.create('glimmer_scythe', 'malum:scythe')
        .sneakSkill(200, ctx => {
            Malum.addSoulWard(ctx.entity, 2)
        })
        .texture('malum:item/crude_scythe')
        .displayName('流光镰刀')
})

StartupEvents.registry('enchantment', event => {
    event.create('glimmer_harvest', 'malum:soul')
        .malumCategory('scythe')
        .onSpiritHarvest(ctx => {
            ctx.event.add('glimmer', Math.min(ctx.enchantmentLevel, 3))
        })
        .onKill(ctx => ctx.entity.heal(0.5 * ctx.enchantmentLevel))
        .rare()
        .maxLevel(3)
        .displayName('流光收割')
})
```

### 附魔

`malum:soul` 继承 KubeJS 基础附魔构建器。默认使用灵灾精魂掠夺附魔的适用类别与双手槽位。可用 `malumCategory` 选择以下类别，也可使用 KubeJS 的 `category` 或 `weapon`，后一次类别设置生效。

| 类别 | 灵灾判定 |
| --- | --- |
| `soul_hunter` | 可收割灵魂的物品 |
| `scythe` | 镰刀 |
| `staff` | 法杖，沿用灵灾已有的兼容判定 |
| `magic` | 可使用魔法的武器 |

- `onAttack`、`onKill` 读取直接攻击时的主手物品、回旋镰刀本体或灵灾法术弹携带的法杖，普通远程投射物不触发。附魔适用类别不改变伤害来源的判断。
- `onSpiritHarvest` 读取灵灾实际传入的收割物品，仅在已有精魂掉落时执行。回调顺序为镰刀、附魔、饰品，之后非空掉落进入全局收割事件。多个附魔间没有固定顺序。
- `ctx.enchantmentLevel` 为当前附魔的实际等级。装备自身的回调中该字段为零。附魔回调提供 `ctx.entity`、`ctx.stack`、`ctx.target`，收割回调可通过 `ctx.event` 编辑精魂列表。

### 收集效果

`collectionEffect(效果编号, 持续刻数, 增幅等级)` 可添加多种状态，同编号取最后一次设置。持续刻数必须大于零，增幅等级范围为 0 到 255，零代表一级。状态效果先施加，再调用 `onCollected`，随后执行饰品和全局收集回调。

每次灵灾调用精魂收集逻辑时触发一次。物品堆数量不会直接放大效果，`event.item` 是副本。普通地面物品拾取、指令给予或绕开灵灾收集逻辑的掉落不触发。

### 主动技能

`sneakSkill(冷却刻数, 回调)` 在潜行右键使用镰刀时触发。冷却为正整数，按玩家和物品类型共享。服务端先进入冷却再执行脚本，脚本报错也会消耗冷却。普通右键保留灵灾的投掷和升空逻辑，冷却中两种操作均受原版物品冷却限制。护盾已满或容量为零时，上例仍会消耗冷却。

## 0.8.0 法杖与自定义法术弹

### 注册法杖和法术弹

把下例放进 `kubejs/startup_scripts/star_staff.js`，双端同步后重启。法术弹是可复用的脚本配置，使用灵灾已注册的实体和渲染器。脚本编号用于查找配置和保存飞行中的弹体，不会新增可用 `/summon` 召唤的实体编号。

```js
MalumEvents.spellBolts(event => {
    event.create('kubejs:star_bolt')
        .style('hex')
        .velocity(2.5)
        .inaccuracy(0)
        .damageMultiplier(0.6)
        .onLaunch(ctx => {
            if (ctx.caster) Malum.effect(ctx.level, ctx.caster.blockPosition(), 'minor_hexing_smoke', 'arcane')
        })
        .onFlight(3, ctx => {
            const bolt = ctx.projectile
            bolt.setDeltaMovement(bolt.getDeltaMovement().add(0, 0.04, 0))
        })
        .onHit(ctx => {
            if (ctx.target.isAlive()) ctx.target.potionEffects.add('minecraft:slowness', 40, 0)
        })
        .onBlockHit(ctx => {
            Malum.effect(ctx.level, ctx.blockHit.getBlockPos(), 'minor_hexing_smoke', 'aerial')
        })
})

StartupEvents.registry('item', event => {
    event.create('star_staff', 'malum:staff')
        .bolt('kubejs:star_bolt')
        .magicDamage(5)
        .chargeTicks(20)
        .minCharge(0.75)
        .cooldownTicks(60)
        .volley(3, 18, 2)
        .canCast(ctx => !ctx.caster.isInWater())
        .onCast(ctx => {
            if (ctx.charge == 1 && ctx.caster.isPlayer()) Malum.addSoulWard(ctx.caster, 0.5)
        })
        .texture('malum:item/mnemonic_hex_staff')
        .displayName('星辉法杖')
})
```

法杖自动加入 `malum:staff`、`malum:magic_capable_weapon` 标签，沿用灵灾的蓄力粒子、音效、储备充能、耐久和冷却。基础材质为铁，可通过 `tier` 更换。没写 `bolt` 时使用 `malum:hex`，还可直接使用 `malum:auric`、`malum:draining`。三种弹体分别保留灵灾的咒术、点燃、沉默等原生行为。样式不改变法杖近战效果。

| 方法 | 含义 | 默认值 |
| --- | --- | --- |
| `magicDamage(value)` | 法杖附加的魔法伤害属性 | 5 |
| `chargeTicks(ticks)` | 满蓄力时间，1 至 71999 刻 | 15 |
| `minCharge(ratio)` | 最低释放比例，大于零且不超过 1。提前释放不会自动降低每发伤害 | 1 |
| `cooldownTicks(ticks)` | 储备充能耗尽后的冷却，至少 1 刻 | 80 |
| `volley(count, degrees, interval)` | 1 至 32 发，水平总夹角 0 至 360 度，首末两发总延迟不超过 200 刻 | 1 发，无偏移和延迟 |
| `velocity(speed)` | 正的初速度 | 3 |
| `inaccuracy(value)` | 非负随机偏移量 | 0 |
| `damageMultiplier(ratio)` | 每发伤害为施法者当前魔法伤害属性乘以非负倍率 | 1 |

灵灾在命中前会重置目标的无敌时间，多发命中可能明显提高总伤害。延迟弹在施法时就已创建，频繁齐射会增加实体数量。`onFlight` 仅在服务端飞行期间按间隔执行，建议避免在回调中大范围搜索实体。

### 服务端事件

放进 `kubejs/server_scripts/staff_events.js`。这些事件也能观察灵灾原生法杖和法术弹。下例禁止潜行释放星辉法杖，并输出调试记录，正式整合包可移除日志。

```js
MalumEvents.beforeStaffCast(event => {
    if (event.stack.id == 'kubejs:star_staff' && event.caster.isShiftKeyDown()) event.cancel()
})

MalumEvents.staffCast(event => {
    if (event.stack.id == 'kubejs:star_staff') console.info('Cast charge: ' + event.charge)
})

MalumEvents.boltLaunch(event => {
    if (event.type == 'kubejs:star_bolt') console.info('Star bolt launched')
})

MalumEvents.boltHit(event => {
    if (event.type == 'kubejs:star_bolt') console.info('Star bolt hit ' + event.target.type)
})

MalumEvents.boltBlockHit(event => {
    if (event.type == 'kubejs:star_bolt') console.info('Star bolt landed at ' + event.blockHit.getBlockPos())
})
```

- 蓄力达标且魔法伤害不为零时，先检查法杖的 `canCast`，再触发 `beforeStaffCast`。前者返回假或后者调用 `cancel()` 都会取消整轮发射，不消耗充能、耐久和冷却。
- 最后一次发射调用返回后，执行一次 `onCast` 和 `staffCast`，随后才由灵灾结算耐久、充能和冷却。施法上下文包含 `caster`、`level`、`stack` 副本、`hand`、`charge`、`magicDamage`、`count`。其中 `count` 是灵灾的发射循环次数，部分原生法杖每轮会生成多个实体。
- 弹体上下文包含 `projectile`、`level`、`type`、`caster`、`stack` 副本和 `position`。施法者离线或不在当前世界时 `caster` 可能为空。成功伤害生物后提供 `target`，命中方块时提供 `blockHit`。每次先执行法术弹自己的回调，再触发全局事件。区块重新载入不会再次触发发射回调。
- 可在服务端调用 `Malum.fireBolt(caster, stack, 'kubejs:star_bolt')` 额外发射一枚弹体。传入灵灾法杖物品堆，按施法者当前魔法伤害计算。它绕过蓄力、施法事件和资源消耗，返回实体是否成功加入世界。发射回调中嵌套调用会返回假，避免同步递归。
- 法杖上的 `malum:soul` 附魔使用弹体携带的物品堆处理攻击与击杀，射出后切换手持物品不会改用新物品的附魔。

### 示例验收

用 `/give @s kubejs:star_staff` 取得法杖。主手蓄力不足 15 刻、水中施法或按上面的服务端脚本潜行施法时应无弹体。正常满蓄力松手后应只有一条施法记录、三条发射记录，三发分别延迟 0、2、4 刻。命中存活生物应施加缓慢，击中方块应出现烟雾。生存模式还需分别检查有无储备充能时的冷却差异。
