# 本地化与物品题铭出处说明（Localization Notes）

> Minecraft 的 `assets/astraladdon/lang/*.json` 采用严格 JSON 格式，不能写入注释，也不适合掺杂假键污染运行时语言表。因此所有物品诗意题铭（`item.astraladdon.<id>.lore.<n>`）的典故出处、歌词核对与译注统一维护在本文档中，供后续译者与协作者查阅。

## 物品题铭范式

- **键名**：`item.astraladdon.<id>.lore.0`、`.lore.1`……（多行按顺序递增）。
- **呈现**：由 `EquipmentLoreTooltipHandler` 在 `ItemTooltipEvent(EventPriority.LOWEST)` 统一追加于物品悬浮提示最末尾，上方空一行与功能说明/Curios/高级信息隔开；统一使用低饱和冷星灰（`#858D9E`）+ 斜体（`italic`），视觉上退居功能描述之后。

## 题铭出处与译注

| 物品 | 翻译键 | 中文 | 英文 | 出处与译注 |
| :--- | :--- | :--- | :--- | :--- |
| **宿星，群星的君王** (`sovereign`) | `item.astraladdon.sovereign`（沿用 `astral_blade` 题铭） | 宿星，群星的君王 | King of Constellations, Fated Star | 名称致敬《泰拉瑞亚》（*Terraria*）的《灾厄模组》（*Calamity Mod*）中的月亮领主后召唤师武器「天龙，群星的君王」（*King of Constellations, Tenryū*，消耗 4 召唤栏召唤一对天体巨龙）。英文沿用原作的尊号前置语序，保留宿星本名 *Fated Star*，定名为 *King of Constellations, Fated Star*；中文定名为「宿星，群星的君王」。加冕后的宿星底部诗意题铭仍沿用 `astral_blade.lore.0` / `.1`，不单独替换。 |
| **宿星** (`astral_blade`) | `lore.0` / `lore.1` | 剑身为一片凝实的星空<br>群星为证，生死相随 | A sky of stars made solid in a blade<br>As the stars look down in witness, through life and death. | 第二句英文典故参考《权力的游戏 / 冰与火之歌》多斯拉克誓言 *"I swear before the Mother of Mountains as the stars look down in witness."*，译文保留 `"as the stars look down in witness"` 句式以呼应「群星为证，生死相随」。 |
| **星之所归** (`where_stars_return`) | `lore.0` | 指引归家的道路 | Guide my steps home. | 原创短铭，呼应饰品牵引迷途星辰归巢的意象。 |
| **雨季** (`rainy_season`) | `lore.0` / `lore.1` | But now the rains weep o'er his hall,<br>with no one there to hear. | But now the rains weep o'er his hall,<br>with no one there to hear. | 出自乔治·R·R·马丁《冰与火之歌》及美剧《权力的游戏》插曲 *The Rains of Castamere*（《卡斯特梅的雨季》）原词（注意古诗缩写为 `o'er`）。按作者意图，中英文语言包**均保留英文原句**不翻译。 |
| **霞光** (`radiance_prism`) | `lore.0` / `lore.1` | 月光把天空照亮<br>洒下一片光芒 点缀海洋 | Moonlight brightens the sky,<br>spilling its glow to adorn the sea. | 出自曲锦楠演唱的《霞光》（动画《精灵世纪》片尾曲）歌词。该曲无官方英文版，英文为意译诗句，后续译其他语种时请以中文原词意象为准。 |
| **夜狩者头冠** (`night_hunter_crown`) | `lore.0` / `lore.1` / `lore.2` | 光辉洒落之路 煽点火种之风<br>相聚而集无须迷惘 谨遵吾之所指<br>引弓向远方 皎洁地消散而去 | Path where radiance falls, wind that fans the embers,<br>gather without hesitation and heed where I point.<br>Draw the bow afar, and vanish in blinding white. | 出自久保带人《死神（BLEACH）》浦原喜助施放破道之九十一「千手皎天汰炮」（Senjū Kōten Taihō）的咏唱词节选（日文原句：*光をおとす道、火種を煽る風、集いて惑うな、我が指を見よ……弓引く彼方、皎々として消ゆ*）。英文参照经典英译并精简为三行，贴合武器蓄力与箭雨意象。 |
| **星界躯壳** (`astral_shell`) | `lore.0` | 庇佑我 | Watch over me. | 原创祈愿短铭，英文选用 `Watch over me.` 以呼应本 Mod 宝典中星辰庇佑的清冷语感。 |
| **瓶中繁星** (`bottled_stars`) | `lore.0` | 予以繁星 | Bestow the stars. | 原创祝祷短铭，四字凝练感对应英文 `Bestow the stars.`。 |
| **星佑十字章** (`starblessed_ankh`) | `lore.0` | 自天佑之，吉无不利 | Blessed by Heaven, all brings good fortune. | 出自《周易·大有卦·上九》爻辞「自天佑之，吉无不利」。英文呼应物品名 `Starblessed Ankh` 的「天佑/星佑」意象。 |
| **天秤座** (`libra`) | `lore.0` | 昭昭之祸，即冥冥之罚 | The ruin laid bare in daylight is the judgment passed in the unseen. | 出自清·蒲松龄《聊斋志异·卷一·妖术》篇末「异史氏曰：『鬼狱渺茫，恶人每以自解；而不知昭昭之祸，即冥冥之罚也。可勿惧哉！』」。英文严格保留「昭昭（白日明见、现世显露）」与「冥冥（幽微难见、天理阴司）」的对照，以及「祸（灾祸覆灭）」与「罚（冥冥裁决）」的因果对应。 |
