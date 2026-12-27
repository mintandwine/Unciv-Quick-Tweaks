# Quick Tweaks storage

The two finite automatic-save limits are preferences in GameSettings. The menu editor and the edit transaction both call QuickTweaksSaveRetention. The implementation borrows the native autosave retention calculation through UncivFiles.savesBeyondLimit, leaving native autosave behavior unchanged.

Only exact generated filenames in the installation's local SaveFiles directory are pruned. The common manual save writer persists player ownership for generated-looking names. Cleanup never scans mods, other save directories or arbitrary temporary files. Recovery files are written before loading an edited candidate; excess files are pruned after successful load. A pre-write prune prevents repeated attempts from growing history when cleanup is failing.

Tests live in tests/src/com/unciv/quicktweaks/storage (com.unciv.logic package so the existing build filter includes them). UI coverage is in the navigation smoke workflow. Feature originals and verification records are under tools/save-retention.
