import com.unciv.build.BuildConfig
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

// Java 21+ deprecates dynamic agent loading: https://openjdk.org/jeps/451
val mockitoAgent = configurations.create("mockitoAgent")

// Support Gradle 9 caching seeing the mockito agent
private class MockitoAgentArgumentProvider(
    @get:Classpath val agentJar: FileCollection
) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> =
        listOf("-javaagent:${agentJar.singleFile}")
}

dependencies {
    testImplementation(libs.junit)
    @Suppress("AvoidDuplicateDependencies") // false positive
    testImplementation(libs.mockito)
    @Suppress("AvoidDuplicateDependencies")
    mockitoAgent(libs.mockito) { isTransitive = false }
}

tasks {
    test {
        workingDir = file("../android/assets")
        testLogging.lifecycle {
            events(
                    TestLogEvent.FAILED,
                    TestLogEvent.STANDARD_ERROR,
                    TestLogEvent.STANDARD_OUT
            )

            exceptionFormat = TestExceptionFormat.FULL
        }

        jvmArgumentProviders.add(MockitoAgentArgumentProvider(mockitoAgent))

        // Forward latency-test save file path to the test JVM
        System.getProperty("unciv.nextTurnSaveFile")?.let { systemProperty("unciv.nextTurnSaveFile", it) }
    }
}

sourceSets {
    test {
        java.srcDir("src")
    }
}

eclipse.project {
    name = "${BuildConfig.appName}-tests"
}

// Real-window UI verification; the window stays hidden and all output stays in this workspace.
tasks.register<JavaExec>("quickTweaksUiSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.dev.QuickTweaksUiSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/ui-smoke/data").absolutePath)
}

// Management workflow test. Its presets and campaigns are isolated from player data.
tasks.register<JavaExec>("quickTweaksManagementSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.dev.QuickTweaksManagementSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/management-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/management-smoke/data").absolutePath)
}

// The reported menu crash, with its save plus pre-city / founded-city / empty-unit cases.
tasks.register<JavaExec>("quickTweaksMenuSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.dev.QuickTweaksMenuSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/menu-crash-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/menu-crash-smoke/data").absolutePath)
}

// Batch 1 UI verification uses a separate module and isolated game data.
tasks.register<JavaExec>("quickTweaksBatch1Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch1.QuickTweaksBatch1Smoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/batch1/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/batch1/ui-smoke/data").absolutePath)
}

// Quick Tweaks entry from the game menu; isolated player data and real UI input.
tasks.register<JavaExec>("quickTweaksNavigationSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.navigation.QuickTweaksNavigationSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/navigation/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/navigation/ui-smoke/data").absolutePath)
}

// Foreign improvement rights reuse the tile-rule editor and preset transaction.
tasks.register<JavaExec>("quickTweaksTerritorySmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch1.QuickTweaksTerritorySmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/batch1/territory/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/batch1/territory/ui-smoke/data").absolutePath)
}

// Ability bundles use the same transaction and bounded saves; this workflow owns its fixture folder.
tasks.register<JavaExec>("quickTweaksAbilitiesSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch2.QuickTweaksAbilitiesSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/batch2/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/batch2/ui-smoke/data").absolutePath)
}

// Wheel, back navigation and deliberate dismissal; isolated from player saves.
tasks.register<JavaExec>("quickTweaksUxSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.navigation.QuickTweaksUxSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/ux/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/ux/ui-smoke/data").absolutePath)
}
// Regression for minimized/transient drawable sizes versus genuine window resizing.
tasks.register<JavaExec>("quickTweaksRestoreSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.navigation.QuickTweaksRestoreSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/restore/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/restore/ui-smoke/data").absolutePath)
}
// Batch 3 access, native upgrades/promotion picker, shared conditions and preset/reset flow.
tasks.register<JavaExec>("quickTweaksAccessSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch3.QuickTweaksAccessSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/batch3/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/batch3/ui-smoke/data").absolutePath)
}
// Batch 4 UI/native birth checks use isolated campaign data and bounded save fixtures.
tasks.register<JavaExec>("quickTweaksWaterSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch4.QuickTweaksWaterSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/batch4/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/batch4/ui-smoke/data").absolutePath)
}
// Testing tools use the shared save transaction and a separate, disposable campaign fixture.
tasks.register<JavaExec>("quickTweaksTestModeSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.testmode.QuickTweaksTestModeSmoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/testmode/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/testmode/ui-smoke/data").absolutePath)
}

// Independent feature-preservation rules; rendered input and isolated player data.
tasks.register<JavaExec>("quickTweaksPreservationSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.batch1.preservation.QuickTweaksPreservationSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/preservation/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/preservation/ui-smoke/data").absolutePath)
}

// Catch1 passage + existing Placement, real input and bounded isolated saves.
tasks.register<JavaExec>("quickTweaksCatch1Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch1.QuickTweaksCatch1Smoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch1/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/catch1/ui-smoke/data").absolutePath)
}
// Catch2 original Policy effects, native persistence and bounded isolated saves.
tasks.register<JavaExec>("quickTweaksCatch2Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch2.QuickTweaksCatch2Smoke")
    workingDir = file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch2/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir=" + rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home=" + rootProject.file("build/quick-tweaks-tests/tools/catch2/ui-smoke/data").absolutePath)
}
// Catch2 category/personal scope extension, isolated rendered player data.
tasks.register<JavaExec>("quickTweaksCatch2ExpandedSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch2.QuickTweaksCatch2ExpandedSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch2-expanded/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/catch2-expanded/ui-smoke/data").absolutePath)
}
// Catch3 native events and shared previous-menu routes, isolated from player saves.
tasks.register<JavaExec>("quickTweaksCatch3Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch3.QuickTweaksCatch3Smoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch3/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/catch3/ui-smoke/data").absolutePath)
}
// Catch4 and Zatch1 use isolated rendered fixtures, the shared transaction and native reward paths.
tasks.register<JavaExec>("quickTweaksCatch4Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch4.QuickTweaksCatch4Smoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch4/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/catch4/ui-smoke/data").absolutePath)
}

// Catch5 uses the existing editors and bounded save transaction with isolated player data.
tasks.register<JavaExec>("quickTweaksCatch5Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.catch5.QuickTweaksCatch5Smoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/catch5/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/catch5/ui-smoke/data").absolutePath)
}
// Datch1 garrison selection uses isolated player data and the shared save transaction.
tasks.register<JavaExec>("quickTweaksDatch1Smoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.datch1.QuickTweaksDatch1Smoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/datch1/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/datch1/ui-smoke/data").absolutePath)
}

// Merged naval-slot checks use isolated player profiles.
tasks.named<Test>("test") {
    systemProperty("quickTweaks.projectRoot",rootProject.file("build/quick-tweaks-tests").absolutePath)
    systemProperty("user.home",rootProject.file("build/quick-tweaks-tests/tools/datch3-conditions/unit-data").absolutePath)
    systemProperty("java.io.tmpdir",rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath)
    doFirst {rootProject.file("build/quick-tweaks-tests/tools/datch3-conditions/unit-data").mkdirs(); rootProject.file("build/quick-tweaks-tests/tools/temp").mkdirs()}
}
tasks.register<JavaExec>("navalSlotSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.datch1.navalslot.NavalSlotSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/naval-slot/merge-test/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/naval-slot/merge-test/ui-smoke/data").absolutePath)
}
tasks.register<JavaExec>("navalCombatSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.datch1.navalslot.NavalCombatSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/naval-slot/merge-test/combat-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/naval-slot/merge-test/combat-smoke/data").absolutePath)
}

tasks.register<JavaExec>("deploymentSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.datch2.DeploymentSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/datch2/ui-smoke").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/datch2/ui-smoke/data").absolutePath)
}
// City-specific order, navigation and shared preset/save pipeline; isolated player data.
tasks.register<JavaExec>("citySettingsSmoke") {
    dependsOn(tasks.named("testClasses"))
    classpath=sourceSets["test"].runtimeClasspath
    mainClass.set("com.unciv.quicktweaks.city.CitySettingsSmoke")
    workingDir=file("../android/assets")
    args(rootProject.file("build/quick-tweaks-tests/tools/datch3-canal/ui-final").absolutePath)
    jvmArgs("-Djava.io.tmpdir="+rootProject.file("build/quick-tweaks-tests/tools/temp").absolutePath,
        "-Duser.home="+rootProject.file("build/quick-tweaks-tests/tools/datch3-canal/ui-final/data").absolutePath)
}