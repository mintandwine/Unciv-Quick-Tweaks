# Quick Tweaks · 玩家指南 / Player guide

[中文](#zh) · [English](#en) · [功能清单 / Feature map](Quick%20Tweaks%20Roadmap.md)

<a id="zh"></a>
## 中文

**只想试一次？** 双击 **Start Quick Tweaks.cmd**，打开单人战役，在自己的回合轻按一下左侧 **Shift**。也可以点 **Menu → Quick Tweaks**。如果按钮是灰色，先停下自动操作，等本回合开始、存档结束。

### 试着让自己的 Warrior 多走一格

1. 打开 **Edit unit / building / nation stats**，在 **Civilopedia** 找到 **Warrior**，点 **Edit stats**。玩其他规则集时，换成自己已有的兵种。
2. 点 **Applies to** 切到 **my nation**，把 **Movement** 从 2 改成 3，点 **Apply and reload**。重读不会结束回合。
3. 打开 **All edits** 检查修改。下回合恢复移动力后，选中一名 Warrior 查看上限。这个设置覆盖自己现有和以后获得的所有 Warrior。换成 **all nations**，其他文明的 Warrior 也会受影响。
4. 想改回去，在 **All edits** 找到这项点 **Reset**。想回到点击前的战局，用 **Load Game** 读取同回合带 **(backup)** 的存档。

**先手动存一份重要战役。** 每次应用会留下修改前和修改后的存档。两类默认各保留最近 5 份，所有战役共用名额。到 **Settings → Automatic saves... → Save limits and clean up** 可分别设为 1–100。原版回合自动存档有自己的上限，手动存档不参与 Quick Tweaks 的自动清理。

### 选一个玩法

| 想做的事 | 在 Quick Tweaks 里怎么做 |
| --- | --- |
| 在绿洲和自然奇观上建 Citadel | **Tile rules → New placement rule**，下拉框选 **Oasis and Natural wonders**，只勾 **Great Improvements** 并应用。已有规则可用 **Edit**。若单位进不了奇观，另开 **Terrain passage**。要保留森林或丛林，另设 **Feature preservation**。 |
| 建城送两个 Worker | **Event rules → New rule**，把 **When** 设为 **Found City**，**Do** 选 **Gain Unit**，选 **Worker** 和数量 2。下次真正建城才触发，附近要有合法空位。 |
| 给一座城安排总督 | 在 **Governors** 启用并设置名额。打开自己的城市，点 **City Quick Tweaks → Governor**，选 **Scholar** 提供 Science。这个角色的具体效果也能自定义。 |
| 让两座远城之间调兵 | **Outpost redeployment** 选择 **Direct transfer** 和合适的端点。让陆军站在起点，保留移动力且当回合没用过攻击，点 **Redeploy**。 |
| 给事件加一段剧情 | 打开 **Story popups → Enable story popups**，在 **Story templates** 选一个模板。也可在已有 **Event rules** 的 **Story text** 里写对白，奖励成功后显示。 |
| 快速验证科技门槛 | **Settings → Test mode...** 勾 **Enable Test mode (My nation)**，选科技，点 **Research selected + prerequisites**。也可用 **+10,000 Gold**、**+10,000 Culture** 或开启新购单位立即移动。 |

找不到入口时，用 **Search Quick Tweaks** 搜菜单名或功能词，如 `plant`、`reclaim`、`airlift`。若想找特定单位或晋升，先进入相应编辑器再搜。**Rules check / explain** 能按文明、城市或单位排查条件，查看时不会消耗行动。

### 保存一套规则，下局再用

- **All edits → Save as preset** 保存已应用的设置。另一局打开 **Presets → Preview / apply**，取消不想要的条目，点 **Apply selected**。不兼容的内容会标出并跳过。
- 默认替换同一条修改，保留其他修改。勾 **Replace all campaign edits** 会先清空本局修改。**My nation** 跟着新战役的玩家走，针对具体城市的设置只适用于原战役。
- **Reset** 和 **Reset all edits** 停止相应规则。已经拿到的奖励、完成的升级、改过的地形仍在。预设不会重发一次性奖励。海陆军叠在同格时，先把它们分开再关 **Naval slot (experimental)**。

### 文件与兼容性

把启动器所在文件夹当作起点。**QuickTweaks/SaveFiles/** 存战役，**QuickTweaks/presets/** 存预设，**QuickTweaks/mods/** 放本局需要的内容模组。首次运行或保存后才会出现部分文件夹。迁移时先退出游戏，复制存档和预设，保留原件。请用同版本 Quick Tweaks 继续修改过的战役。

只支持单人战役。部分功能曾分别用 DeCiv Redux 7.4 和 Fantasia 3.2 验证。实际选项取决于当前规则集，内容模组需另行安装。

---

<a id="en"></a>
## English

**To start**, double-click **Start Quick Tweaks.cmd** and open a single-player campaign. Tap **Left Shift** on the map or use **Menu → Quick Tweaks**. If editing is unavailable, stop autoplay and wait for your turn and any save in progress to finish.

### Give your Warriors one extra move

1. Open **Edit unit / building / nation stats**. Find **Warrior** in the **Civilopedia** and choose **Edit stats**. In a different ruleset, pick a unit type you own.
2. Set **Applies to** to **my nation**. Change **Movement** from 2 to 3 and choose **Apply and reload**. Your turn continues.
3. Check **All edits**. Select a Warrior after movement refreshes next turn. This affects every current and future Warrior you own. Choose **all nations** to include other civilizations' Warriors.
4. Choose **Reset** beside the entry in **All edits** to remove the rule. For the position just before the edit, use **Load Game** and pick the matching **(backup)** save.

**Make a manual save before experimenting with an important campaign.** Each application saves the position before and after the change. Quick Tweaks keeps the latest five of each across campaigns by default. Set each limit to 1–100 under **Settings → Automatic saves... → Save limits and clean up**. Turn autosaves have their own limit. Quick Tweaks cleanup leaves manual saves alone.

### Try a rule

| Goal | Steps in Quick Tweaks |
| --- | --- |
| Build a Citadel on an Oasis or a Natural Wonder | In **Tile rules → New placement rule**, pick **Oasis and Natural wonders**. Check only **Great Improvements** and apply. Use **Edit** for an existing rule. Set **Terrain passage** separately if the unit cannot enter a wonder. Use **Feature preservation** to keep Forest or Jungle. |
| Get two Workers when you found a city | In **Event rules → New rule**, set **When** to **Found City** and **Do** to **Gain Unit**. Pick **Worker** and 2. Found a new city with room for the units. |
| Give one city a governor | Enable **Governors** and set the number of slots. Open an owned city, choose **City Quick Tweaks → Governor**, and pick **Scholar** for Science. You can customize the role's effects. |
| Transfer troops between distant cities | In **Outpost redeployment**, choose **Direct transfer** and eligible endpoints. On the starting tile select a land military unit that has movement left and has spent no attacks. Choose **Redeploy**. |
| Add a scene to an event | Choose **Story popups → Enable story popups**, then **Story templates**. Or add **Story text** to an existing rule under **Event rules** to show it after the reward succeeds. |
| Check a technology requirement | In **Settings → Test mode...**, tick **Enable Test mode (My nation)**. Choose a technology and **Research selected + prerequisites**. You can also use **+10,000 Gold**, **+10,000 Culture** or allow newly purchased units to move immediately. |

Use **Search Quick Tweaks** to find menu headings such as `plant`, `reclaim` or `airlift`. Search for individual units and promotions inside their editors. **Rules check / explain** checks conditions for a civilization, city or unit without spending an action.

### Save a setup for your next game

- **All edits → Save as preset** captures applied settings. In another game choose **Presets → Preview / apply**, uncheck unwanted entries and click **Apply selected**. Incompatible entries are marked and skipped.
- By default a selection replaces the whole matching edit and keeps unrelated edits. **Replace all campaign edits** clears current edits first. **My nation** follows the player. Individual city settings belong to their original campaign.
- **Reset** or **Reset all edits** stops the rules. Earned rewards, upgrades and terrain changes remain. Presets never repeat one-off grants. Separate mixed military stacks before disabling **Naval slot (experimental)**.

### Files and compatibility

Look beside the launcher. Campaigns live in **QuickTweaks/SaveFiles/**, reusable presets in **QuickTweaks/presets/**, and content mods in **QuickTweaks/mods/**. Some folders appear on first use. Close the game before copying saves and presets. Keep the originals and continue edited campaigns with the same Quick Tweaks version.

Single-player only. Selected features have been checked separately with DeCiv Redux 7.4 and Fantasia 3.2. The active ruleset determines available choices. Install content mods separately.
