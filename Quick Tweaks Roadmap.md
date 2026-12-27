# Quick Tweaks · 功能清单与后续想法 / Feature map and ideas

**v0.1.0 · Unciv 4.22.3 · Windows 64-bit**  
[先试一个修改 / Try your first edit](Quick%20Tweaks%20Guide.md)

表内功能已实现。左列是开发时的编号，游戏里请搜中间一列的英文菜单名。  
Everything in this table is implemented. The first column is a development label. Use the middle column to find the feature in the game.

## 规则与数值 / Rules and stats

| 编号 / Group | 入口 / Menu | 用途 / What it does |
| --- | --- | --- |
| Core | **Civilopedia → Edit stats** | 给一种 Unit 调战力、移动力、射程和成本。改 Building、Wonder、Improvement 的常用数值和产出，或给指定 Nation 加成。<br>Change unit stats and costs, adjust building, wonder and improvement values, or give a named nation bonuses. |
| Batch 1 | **Tile rules** | 指定地形上允许的改良，保护遗迹免遭自动替换，按外交关系允许境外施工。可同时选 **Oasis and Natural wonders**。<br>Control placement, protect ruins from automated replacement, and allow work abroad by relationship. One option covers both Oasis and Natural wonders. |
| Batch 2 | **Ability bundles** | 借用、组合已有能力，设置生效条件。例如只在 Golden Age 允许攻击后继续移动。<br>Combine compatible abilities and conditions, such as moving after an attack during a Golden Age if movement remains. |
| Batch 3 | **Unit access / upgrades / promotions** | 借用特色兵种、增加升级目标和可选晋升。原本需要的科技、资源与费用仍要满足。<br>Borrow unique units, add alternative upgrades or offer promotions. Normal technology, resource and cost requirements still apply. |
| Batch 4 | **Owned-water access** | 用本城拥有的非湖泊水格开放沿海建筑与海军。内陆 Harbor 仍需真实连通的水路。<br>Let inland cities use owned non-lake water for coastal construction and naval units. Harbor connections still need a real water route. |
| Catch 1 | **Feature preservation** · **Terrain passage** | 独立控制建造时是否保留地形要素、单位能否进入特定地形。放置权限另设。<br>Keep selected features during construction or let eligible units cross terrain. Placement is a separate rule. |
| Catch 2 + 4 | **Original abilities** | 修改、停用或借用受支持的 Policy、Belief、Promotion、Unit、Building、Wonder、Nation 持续效果。Technology 和 Improvement bonuses 只开放部分数值。<br>Edit, disable or borrow supported ongoing effects across seven categories. Technology and improvement bonuses expose selected numbers only. |
| Catch 3 + 4 | **Event rules** | 用 **When → If → Do** 组合事件、条件与奖励。可送资源点数或单位，给战斗胜者治疗或 XP，部分事件可触发 Culture bomb。<br>Combine triggers, conditions and rewards. Grant stored yields or units, heal a victor, award XP, or claim territory on eligible events. |
| Catch 5 | **Adjacency effects** | 持续改变产出，或在完工时给一次奖励。可检查相邻奇观、绿洲、河流、淡水等。<br>Give ongoing yields or a completion reward based on nearby wonders, oases, rivers, fresh water and more. |

## 城市、地图与胜利 / Cities, maps and victories

| 编号 / Group | 入口 / Menu | 用途 / What it does |
| --- | --- | --- |
| Datch 1 | **Garrison eligibility** · **Naval slot (experimental)** | 选择可驻军的兵种。另可允许同文明一陆军、一海军和一平民在城市或水域同格。水上交战先打舰船。<br>Choose eligible garrisons. Optionally stack one land military unit, one ship and one civilian of the same nation in cities or on water. Ships defend first on water. |
| Datch 2 | **Deployment locations** · **City Quick Tweaks → Deployment order** | 让新造或购买的军队优先出现在城中心、Citadel、Fort 或指定设施。城市可继承总设置，或用 **Choose on map** 指定优先格。<br>Order city and camp spawn points for trained or purchased troops. Individual cities can inherit the order or pick a preferred tile. |
| Datch 3a | **Tile rules → Canal passage** | 让舰船通过指定陆地改良。<br>Let ships cross selected land improvements. |
| Datch 3b–e | **Plant Features** · **Change Base Terrain** · **Flood / Reclaim** | 种树、改基础地形、在相邻陆地和水域间转换。可设工期、科技、邻接条件和晋升资格。**Flood / Reclaim 会清除目标格上的地形要素、改良、资源和道路。**<br>Plant features, convert terrain, flood or reclaim adjacent tiles. Set work times, technologies, adjacency or promotion requirements. **Flood / Reclaim clears features, improvements, resources and roads on the target.** |
| Datch 4 | **Outpost redeployment** | 在合格的城市和据点间沿路调兵或直接传送。使用后耗尽剩余行动。<br>Redeploy land troops by road or direct transfer between eligible endpoints. This spends the rest of the unit's turn. |
| Datch 5 | **Governors** · **City Quick Tweaks → Governor** | 设名额、角色加成与城市事件奖励，可每完成一条 Policy 分支增加一名额。<br>Set slots, role bonuses and local event rewards. Optionally earn a slot per completed Policy branch. |
| Datch 6 | **Religious Victory** · **Happiness Victory** | 宗教胜利要求自己创立的宗教在每个存活主要文明（含自己）过半城市占主导。幸福胜利默认需 5 次 Golden Age 和 10 次 We Love the King Day。两种胜利都可与原版目标同时显示在 **Victory status**。<br>Spread your founded religion to a majority of cities in every surviving major civilization, including yours. Alternatively, reach both celebration targets, by default 5 Golden Ages and 10 We Love the King Day celebrations. Both options coexist with standard victories. |

## 剧情、AI 与日常工具 / Stories, AI and everyday tools

| 编号 / Group | 入口 / Menu | 用途 / What it does |
| --- | --- | --- |
| Eatch 1 | **Story popups → Story templates** | 自定义事件对白，或在奖励成功后显示文本。四种模板和一个填好的示例，支持预设。<br>Write an event scene or attach text to a successful reward. Four templates and a filled example work with presets. |
| Eatch 2 | **AI preferences** | 调整 AI 对建筑产出、军队、Worker 和 Work Boat 的评分以及对所需奢侈品的优先级。开启额外胜利时 AI 也会考虑相关目标。<br>Weight building yields, military and worker production, and requested luxuries for major AI nations. Custom victories also influence relevant choices. |
| Zatch 1 | **Rules check / explain** · **All edits → Explain** | 查看目标、范围和条件，排查部分动作无法使用的原因，如 Redeploy 缺科技。<br>Inspect targets, scope, conditions and supported action blockers, such as a missing technology for Redeploy. |
| Zatch 2 | **Search Quick Tweaks** · **Left Shift** | 搜菜单或子菜单。可分别为 Test mode、All edits、Presets 绑定快捷键，默认未绑定。<br>Search menu headings and shortcuts. Test mode, All edits and Presets have optional, initially unbound hotkeys. |
| Core | **All edits** · **Presets** · **Settings** | 查看、撤销、复用规则，调整自动存档上限，打开测试工具。<br>Review, reset and reuse edits, set save limits or open testing tools. |
| Comfort | **Settings → Display → UI → Blink typing cursor** | 在游戏设置里关闭输入光标闪烁。编辑器支持滚轮与返回上一级。<br>Turn off cursor blinking in game settings. Editors support wheel scrolling and back navigation. |

## 以后可以尝试 / Ideas only

以下是备选方向，**当前版本未提供**，没有排期。  
These are ideas for future work, **outside this release**. No dates are set.

- 把多个剧情事件串成有分支、能记住进度的任务线。 / Link scenes into branching quests with persistent progress.
- 将几条经过平衡测试的规则整理成可直接套用的主题预设。 / Publish playtested, themed preset packs.
- 让更多自定义动作解释具体缺少的条件。 / Explain blockers for more custom actions.
