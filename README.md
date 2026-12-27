# Unciv Quick Tweaks

**Change a rule, try it this turn, and keep it with your campaign.**  
**在游戏里改规则，当回合就能试。改动随这局存档保存。**

Unofficial Windows 64-bit edition based on [Unciv 4.22.3](https://github.com/yairm210/Unciv/releases/tag/4.22.3) · Single-player · Quick Tweaks v0.1.0

[中文安装](#zh) · [English setup](#en) · [玩家指南 / Player guide](Quick%20Tweaks%20Guide.md) · [功能清单 / Feature map](Quick%20Tweaks%20Roadmap.md)

<a id="zh"></a>
## 中文安装

想让自己的 Warrior 多走一格、让舰船穿过 Fort，或给建城事件写一段对白？Quick Tweaks 把这些规则放进游戏菜单。可以存成预设，带去下一局。

**这是带独立启动器的 Unciv 桌面修改版。** 它使用原版 Windows 包里的 Java，原版程序可以继续用。请勿把 ZIP 放进游戏的 Mods 菜单。

1. 打开 [Unciv 4.22.3 发布页](https://github.com/yairm210/Unciv/releases/tag/4.22.3)，在 **Assets** 下载 **Unciv-Windows64.zip**。解压后找到 **Unciv.exe** 和同级的 **jre** 文件夹。
2. 在本项目 GitHub 页右侧点 **Releases**，下载 **Quick-Tweaks-v0.1.0-windows64.zip**。GitHub 自动生成的 **Source code** 给开发者用。
3. 打开 ZIP，把里面整个 **Quick-Tweaks-v0.1.0** 文件夹拖到 **Unciv.exe** 旁边。打开拖出来的文件夹，双击 **Start Quick Tweaks.cmd**。
4. 进入单人游戏，轻按左侧 **Shift** 或打开 **Menu → Quick Tweaks**。改好后点 **Apply and reload**。原版和本版分开保存，第一次看不到原版存档是正常的。

**马上试试** · 从 **Load Game** 载入 **Eatch1 story templates demo**。进入 Rome，用 Gold 购买 Monument，回到地图看 **The first public ledger** 弹窗，并获得 25 Culture。再试试没有 Scholar 的 Antium，比较两座城市的区别。

**重要存档请先手动备份。** 修改过的战役请用 Quick Tweaks 打开。卸载或换版本前，先把 **QuickTweaks/SaveFiles** 和 **QuickTweaks/presets** 复制到安全位置。

<a id="en"></a>
## English setup

Give your Warriors one more move, let ships cross a Fort, or write a scene for the founding of a city. Save the rules as a preset to use them in another campaign.

**Quick Tweaks is a modified desktop build of Unciv with its own launcher.** It uses the Java runtime in the Windows game download. You can keep playing the original game. The in-game Mods menu cannot install this build.

1. Download **Unciv-Windows64.zip** from the [Unciv 4.22.3 release](https://github.com/yairm210/Unciv/releases/tag/4.22.3) and extract it. Locate **Unciv.exe** and the **jre** folder beside it.
2. Under **Releases** in this GitHub repository, download **Quick-Tweaks-v0.1.0-windows64.zip**. The automatic **Source code** downloads are for developers.
3. Drag the **Quick-Tweaks-v0.1.0** folder out of the ZIP and place it beside **Unciv.exe**. Open that folder and double-click **Start Quick Tweaks.cmd**.
4. In a single-player campaign, tap **Left Shift** or open **Menu → Quick Tweaks**. Choose **Apply and reload** after an edit. This edition keeps its own saves, so an empty list of your original campaigns is normal.

**Try it now** · Choose **Load Game → Eatch1 story templates demo**. In Rome, buy a Monument with Gold and return to the map. Read **The first public ledger** and receive 25 Culture. Compare it with Antium, which has no Scholar.

**Make a manual backup of important campaigns.** Continue edited campaigns with Quick Tweaks. Before removing or replacing this version, copy **QuickTweaks/SaveFiles** and **QuickTweaks/presets** somewhere safe.

### Folder layout / 正确的文件位置

```text
unciv-windows64/
  Unciv.exe
  jre/
    bin/javaw.exe
  Quick-Tweaks-v0.1.0/
    Start Quick Tweaks.cmd
    QuickTweaks/
      Unciv.jar
      SaveFiles/
```

### More demos / 更多示例

| Load Game | Try this / 试一下 |
| --- | --- |
| **Datch6 happiness victory demo** | Open **Victory status** with **F8**, close it and choose **Next turn** to reach the final target. / 用 **F8** 查看 **Victory status**，关掉后点 **Next turn** 达成最后一个目标。 |
| **Datch6 religious victory demo** | Select **Final conversion** on Rome and choose **Spread Buddhism**. / 在 Rome 选中 **Final conversion**，点 **Spread Buddhism**。 |
| **Eatch2 AI preferences demo** | Advance one turn. Reload, choose **AI preferences → Reset AI preferences**, and repeat. Watch Greece's Worker choose Silver or Copper. / 推进一回合，再重读示例，点 **AI preferences → Reset AI preferences** 后重复，比较 Greece 的 Worker 选择 Silver 还是 Copper。 |

### Source and credits / 源码与致谢

This independent modification is based on [Unciv by Yair Morgenstern and contributors](https://github.com/yairm210/Unciv). The code is available under the [Mozilla Public License 2.0](LICENSE). See [upstream credits and asset licenses](docs/Credits.md). For the corresponding source, open the **v0.1.0** release of **Unciv-Quick-Tweaks** on GitHub and select **Source code (zip)**. Build instructions are in **docs/BUILD.md** in the source tree.

本项目基于 Unciv 社区的工作独立修改。代码沿用 [MPL 2.0](LICENSE)，素材署名和授权见 [Credits](docs/Credits.md)。在本项目 GitHub 的 **v0.1.0** 发布页点 **Source code (zip)** 即可取得本版对应的源码，编译说明在源码的 **docs/BUILD.md**。
