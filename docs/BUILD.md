# Build Quick Tweaks for desktop

This source tree contains the desktop build of Quick Tweaks v0.1.0, based on [Unciv 4.22.3](https://github.com/yairm210/Unciv/tree/4.22.3). The upstream license and asset credits are in [LICENSE](../LICENSE) and [Credits](Credits.md). Upstream publishing workflows, signing files, local profiles and optional mod downloads are excluded. This release targets Windows 64-bit. Android packaging is outside this release.

## Build

Use JDK 21. Point JAVA_HOME to the JDK directory, open PowerShell in the repository root and run the following command. The Gradle wrapper downloads Gradle and dependencies on first use.

```powershell
.\gradlew.bat :desktop:dist
```

The game is written to `desktop/build/libs/Unciv.jar`. To try it, create a new folder next to the original Windows game's `Unciv.exe`. Put the supplied `Start Quick Tweaks.cmd` inside it. Create a `QuickTweaks` subfolder beside the launcher and place the built JAR inside that subfolder. Keep this test folder separate from any existing playthrough.

## Focused checks

```powershell
.\gradlew.bat :tests:test --tests "com.unciv.logic.QuickTweaksSaveRetentionTests" --tests "com.unciv.quicktweaks.batch1.QuickTweaksBatch1Tests.combinedPlacementIsFirstAndAppliesToBothTerrains" --tests "com.unciv.quicktweaks.datch2.DeploymentColdLoadTests.targetValidationWorksBeforeBaseUnitRulesetIsInitialized"
```

These checks cover save retention and manual saves, combined placement, and validation during loading. Some other development checks expect local fixtures or third-party rulesets. Those are outside this distribution.

## Generate the four example campaigns

After building and compiling the tests, run this in PowerShell from the repository root. Use an empty output directory. The demos come from test fixtures and include no player campaigns.

```powershell
$root = (Get-Location).Path
$demo = Join-Path $root 'build/demo-check'
if (Test-Path -LiteralPath $demo) { throw 'Choose a new, empty output directory.' }
New-Item -ItemType Directory -Path "$demo/SaveFiles" -Force | Out-Null
$cp = "$root/desktop/build/libs/Unciv.jar;$root/tests/build/classes/kotlin/test"
function Invoke-QuickTweaksDemo([string]$class, [string[]]$files) {
    & "$env:JAVA_HOME/bin/java.exe" "-Duser.home=$demo" "-Djava.io.tmpdir=$demo" -cp $cp "com.unciv.quicktweaks.$class" @files
    if ($LASTEXITCODE -ne 0) { throw "Failed to generate $class" }
}
Push-Location $demo
try {
    Invoke-QuickTweaksDemo 'eatch1.StoryTemplateChecks' @("$demo/SaveFiles/Eatch1 story templates demo")
    Invoke-QuickTweaksDemo 'datch6.HappinessVictoryChecks' @("$demo/SaveFiles/Datch6 happiness victory demo")
    Invoke-QuickTweaksDemo 'datch6.ReligiousVictoryChecks' @("$demo/SaveFiles/Datch6 religious victory demo")
    Invoke-QuickTweaksDemo 'eatch2.VictoryPrioritiesChecks' @("$demo/AI fixture")
    Invoke-QuickTweaksDemo 'eatch2.AiPreferencesChecks' @("$demo/AI fixture","$demo/SaveFiles/Eatch2 AI preferences demo")
} finally { Pop-Location }
```

Copy only these four generated demo files to the new test profile's `QuickTweaks/SaveFiles/`. For a release include the launcher, built JAR, four demos, README, both player guides, LICENSE and docs/Credits.md. Publish the matching source at the same release tag.

## Where to look

- [Quick Tweaks menu](../core/src/com/unciv/quicktweaks/navigation/QuickTweaksHomePopup.kt) and [feature folders](../core/src/com/unciv/quicktweaks/)
- [Campaign settings](../core/src/com/unciv/logic/QuickTweaks.kt) and [presets](../core/src/com/unciv/logic/QuickTweaksPresets.kt)
- [Save and reload](../core/src/com/unciv/ui/screens/civilopediascreen/QuickTweaksController.kt) and [retention](../core/src/com/unciv/quicktweaks/storage/)
- [Feature checks](../tests/src/com/unciv/quicktweaks/)
