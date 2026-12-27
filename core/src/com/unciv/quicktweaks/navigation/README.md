# Direct Quick Tweaks menu

Open Menu -> Quick Tweaks. This package supplies a small campaign hub; existing editors work from either a BaseScreen or CivilopediaScreen.

Tile rules, overview, presets and settings can be hosted on WorldScreen. QuickTweaksSavePopup chooses returnToMenu for that host; QuickTweaksController then reopens this hub on the newly loaded WorldScreen. Existing Civilopedia entry points keep their previous return behavior. Stat browsing still uses Civilopedia.

The menu applies the same single-player / current-turn guard as existing editors. Saving still uses the existing recovery and new-save transaction.

Connected source files are listed in tools/navigation/hook-files.json, with pre-change copies in tools/navigation/before. No separate game/runtime copy is created.

Verification task: tests:quickTweaksNavigationSmoke. It exercises all five sections, rule save/reload over the map, overview editing, preset capture/import, settings save, the stat browser and returning to play. Player data is isolated under tools/navigation/ui-smoke.


Current behavior (Catch3 update): previous callbacks and navigateTo now return each editor one level after Apply and reload, rebuilding against current GameInfo. Back to previous and Back to Quick Tweaks are separate. Original abilities category/search and All edits filter/search are preserved; modal dialogs return to their current draft. Direct Civilopedia stat edits retain browsing-page return. See Other md/Quick Tweaks Catch3 Notes.md in the game-folder root. The historical hub-only behavior described above is superseded.
