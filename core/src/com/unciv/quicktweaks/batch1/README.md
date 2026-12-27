# Batch 1 module

This package owns tile-rule data, validation, engine decisions, and UI. The existing QuickTweaks transaction still owns recovery saves and reloads.

- TileRules.kt: portable TileRule DTO, category matching, validation, placement/protection decisions.
- TileRulesPopup.kt: rule list, ready-made templates and editable settings.
- Tests are in tests/src/com/unciv/quicktweaks/batch1, with a hidden-window UI task.

## Engine contract
QuickTweaks.tileRules is an ordered ID-to-rule map. No live ruleset definitions are modified. No saved rules means native behavior. Placement rules are global; protection scope is chosen per rule.

One placement rule per exact terrain name; its allowed filters are OR alternatives. Distinct matching terrain rules all constrain placement. A placement rule replaces the selected terrain's unbuildable/location restriction, while preserving explicit improvement restrictions and the normal civilization/unit/resource/technology checks. Domain checks still exclude land improvements on water.

Great category matching uses Unciv's GreatImprovement marker. Ruins matching uses IsAncientRuinsEquivalent, not English names. All menus read the composed campaign ruleset. Preset references to missing objects are incompatible rather than silently retargeted.

Protection is an automation policy, not a global manual construction ban. The start/continuation guards use AI ownership or the human worker's automated flag. A queued conflicting job is cancelled before countdown; roads/repairs have separate permission. This does not prevent normal ruin exploration.

## Connections and reverting
tools/batch1/hook-files.json lists the existing source files touched. Matching originals are in tools/batch1/before/source. Build Unciv.cmd and the previous installed JAR are also backed up under before.

The connections cover QuickTweaks copy/validation/versioning, preset catalog, overview/settings/review UI, placement checks/feature preservation, worker planning and work start/completion. TileMap.hasGameInfo is annotated Readonly because the purity checker requires it for a read-only legality query.

To disable in a campaign, remove its tile rules in the UI; previous numeric features remain available. Restore source files from before/source and omit this module to remove Batch 1 from the source; restore the prior Build Unciv.cmd as well. The previous JAR accepts earlier saves but deliberately rejects saves with active Batch 1 rules. Do not overwrite a running JAR.

## Formats and checks
Saves with tile rules use compatibility 1000006; earlier numeric-only edits keep 1000005; fully reset games use stock version 4. Typed rules use preset format 2; numeric-only captures keep format 1. The new client reads both.

Build Unciv.cmd runs previous QuickTweaks tests plus this module's tests, packages and installs. Extra verification:
- tests:test --tests com.unciv.quicktweaks.batch1.*Tests
- tests:quickTweaksBatch1Smoke
- tests:quickTweaksMenuSmoke (previous menu-crash regression)

Use the bundled JDK and existing shared Gradle cache. No full source/dependency copy is required.

## Territory extension and later audit
TerritoryRules.kt provides additional foreign-owner/relationship/builder permissions. All qualifying access rules add rights with OR; native outside-border permissions remain valid. The queue entry stores quickTweaksBuilder only when a job borrows this feature permission. That marker survives cloning/save/reload and is removed with its queue entry. Permission loss and menu reset stop feature jobs; ordinary unmarked queues retain native continuation behavior. Reset checks unattended marked jobs too. Loading/adopting eligible work from the first territory release is handled separately from the read-only permission checks.

Active territory rules use save compatibility 1000007; other tile rules retain 1000006. Both use preset format 2. The additional test files and audit copies are listed under tools/audit; player-facing results are in Quick Tweaks Check Results.md. The shared definition copier also leaves remembered filter answers fresh so numeric building yield edits are recognized consistently.

Historical rollback clarification: the pre-Batch-1 binary backup has since been recycled. See tools/batch1/before/Recovery.md in the workspace root. The retained source backups are partial references, not a complete independently buildable historical snapshot; source rollback requires reconstructing and checking later integrations as well.
