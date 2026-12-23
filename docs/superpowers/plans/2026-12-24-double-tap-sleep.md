# ダブルタップスリープ 実装計画

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Pixelのホーム画面の空き領域を2回タップすると画面がロックされるAndroidアプリを作り、その後Xperiaで検証する。

**Architecture:** ライブ壁紙がランチャーからの `COMMAND_TAP` を受け取り、Android非依存の判定部がダブルタップを判定する。成立したら、同じプロセスのユーザー補助サービスが画面をロックする。設定画面は画像の選択と、2つの設定の案内だけを担う。

**Tech Stack:** Kotlin（Android Gradle Plugin内蔵）、Android Gradle Plugin 9.5.3、Gradle 9.9.4、androidx.activity 1.13.1、JUnit 4.13.2

設計書: [2026-12-24-double-tap-sleep-design.md](../specs/2026-12-24-double-tap-sleep-design.md)

## Global Constraints

- 作業場所はこのリポジトリのルート
- `minSdk = 28`、`targetSdk = 37`、`compileSdk` は37
- アプリIDとパッケージ名は `dev.doubletapsleep`
- 通信の権限（`INTERNET`）を追加しない
- ユーザー補助サービスは `canRetrieveWindowContent="false"` とし、イベントを購読しない
- 画面の文言は日本語だけとする
- 上に挙げたもの以外のライブラリを追加しない

## 準備

各ターミナルで最初に実行する。

```bash
# 以降はリポジトリのルートで実行する
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
```

エミュレータの起動（別のターミナルで動かしたままにする）:

```bash
emulator -avd <Android 14 の AVD 名>
```

エミュレータと実機を同時につないでいるときは、`adb devices` で確認したIDを使い、`adb` を `adb -s <ID>` に読み替える。

掲載したTask 1〜5のコードは、計画の作成時に段階ごとのビルド、単体テスト、lintが通ることを確認済み。端末での動作は未確認。lintでは `allowBackup` に関する警告が1件出るが、対応は不要（バックアップを無効にする指定で、最小版では追加の設定を持たない）。

## ファイル構成

| ファイル | 役割 | 作成するTask |
|---|---|---|
| `TapWallpaperService.kt` | 壁紙の描画、タップ通知の受け取り、色の通知 | 1（3〜5で変更） |
| `SettingsActivity.kt` | 設定画面 | 1（4・5で変更） |
| `DoubleTapDetector.kt` | ダブルタップの判定 | 2 |
| `LockAccessibilityService.kt` | 画面のロック | 3 |
| `CenterCrop.kt` | 画像の配置の計算 | 4 |
| `WallpaperImageStore.kt` | 画像の保存と読み込み | 4 |
| `SetupStatus.kt` | 設定状態の読み取り | 5 |

Kotlinのファイルは `app/src/main/java/dev/doubletapsleep/`、テストは `app/src/test/java/dev/doubletapsleep/` に置く。

---

### Task 1: 土台とタップ通知の確認

単色のライブ壁紙だけを作り、`COMMAND_TAP` が届くことを確かめる。**Pixel実機で届かなければ、Task 2以降へ進まない。**

**Files:**
- Create: `.gitignore`
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values/themes.xml`
- Create: `app/src/main/res/values-night/themes.xml`
- Create: `app/src/main/res/drawable/ic_launcher.xml`
- Create: `app/src/main/res/xml/wallpaper.xml`
- Create: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`
- Create: `app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`

**Interfaces:**
- Consumes: なし
- Produces: `class TapWallpaperService : WallpaperService`、`class SettingsActivity : ComponentActivity`、ログのタグ `DoubleTapSleep`

- [ ] **Step 1: Gradleの設定を作る**

`.gitignore`:

```text
.gradle/
build/
local.properties
.idea/
*.iml
.DS_Store
.claude/dev-flow/
```

`settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "double-tap-sleep"
include(":app")
```

`build.gradle.kts`:

```kotlin
plugins {
    id("com.android.application") version "9.5.3" apply false
}
```

`gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
android.useAndroidX=true
```

`app/build.gradle.kts`:

```kotlin
plugins {
    id("com.android.application")
}

android {
    namespace = "dev.doubletapsleep"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.doubletapsleep"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation("androidx.activity:activity:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
```

- [ ] **Step 2: Gradle Wrapperを作る**

```bash
gradle wrapper --gradle-version 9.9.4
```

Expected: `gradlew` と `gradle/wrapper/` ができる。

- [ ] **Step 3: マニフェストとリソースを作る**

`app/src/main/AndroidManifest.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-feature
        android:name="android.software.live_wallpaper"
        android:required="true" />

    <application
        android:allowBackup="false"
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/AppTheme">

        <activity
            android:name=".SettingsActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".TapWallpaperService"
            android:exported="true"
            android:label="@string/wallpaper_label"
            android:permission="android.permission.BIND_WALLPAPER">
            <intent-filter>
                <action android:name="android.service.wallpaper.WallpaperService" />
            </intent-filter>
            <meta-data
                android:name="android.service.wallpaper"
                android:resource="@xml/wallpaper" />
        </service>
    </application>
</manifest>
```

`app/src/main/res/values/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ダブルタップスリープ</string>
    <string name="wallpaper_label">ダブルタップスリープ</string>
</resources>
```

`app/src/main/res/values/themes.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="AppTheme" parent="@android:style/Theme.DeviceDefault.Light" />
</resources>
```

`app/src/main/res/values-night/themes.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="AppTheme" parent="@android:style/Theme.DeviceDefault" />
</resources>
```

`app/src/main/res/drawable/ic_launcher.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="48dp"
    android:height="48dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FF1B2A41"
        android:pathData="M0,0h24v24h-24z" />
    <path
        android:fillColor="#FFFFE8A3"
        android:pathData="M12,4a8,8 0 1,0 8,8a6,6 0 0,1 -8,-8z" />
</vector>
```

`app/src/main/res/xml/wallpaper.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<wallpaper xmlns:android="http://schemas.android.com/apk/res/android"
    android:thumbnail="@drawable/ic_launcher" />
```

- [ ] **Step 4: 壁紙サービスと仮の設定画面を作る**

`app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.graphics.Color
import android.os.Bundle
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            draw(holder)
        }

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                Log.d(TAG, "tap x=$x y=$y preview=$isPreview")
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun draw(holder: SurfaceHolder) {
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
```

`app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.activity.ComponentActivity

class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val button = Button(this).apply {
            text = "壁紙に設定"
            setOnClickListener { openWallpaperPreview() }
        }
        setContentView(button)
    }

    private fun openWallpaperPreview() {
        val component = ComponentName(this, TapWallpaperService::class.java)
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            startActivity(direct)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
```

- [ ] **Step 5: ビルドする**

```bash
./gradlew assembleDebug lintDebug
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 6: エミュレータで通知を確認する**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.doubletapsleep/.SettingsActivity
adb logcat -c
adb logcat -s DoubleTapSleep
```

アプリの「壁紙に設定」から壁紙を適用し、ホーム画面の空き領域をクリックする。

Expected: クリックごとに `tap x=... y=... preview=false` が1行出る。アイコンのクリックとスワイプでは出ない。

- [ ] **Step 7: Pixel実機で同じ確認をする**

PixelのUSBデバッグを有効にして接続し、Step 6を繰り返す。機種、Androidのバージョン、ホームアプリの名前を記録する。

```bash
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Expected: Step 6と同じ。空き領域のタップで1行も出なければここで中止し、透明ウィジェット方式の設計に戻る。

- [ ] **Step 8: コミットする**

```bash
git add .gitignore settings.gradle.kts build.gradle.kts gradle.properties gradlew gradlew.bat gradle app
git commit -m "feat: ライブ壁紙でホーム画面のタップを受け取る"
```

---

### Task 2: ダブルタップの判定

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/DoubleTapDetector.kt`
- Test: `app/src/test/java/dev/doubletapsleep/DoubleTapDetectorTest.kt`

**Interfaces:**
- Consumes: なし
- Produces: `DoubleTapDetector(timeoutMs: Long, slopPx: Int)`、`fun onTap(x: Int, y: Int, timeMs: Long): Boolean`

- [ ] **Step 1: 失敗するテストを書く**

`app/src/test/java/dev/doubletapsleep/DoubleTapDetectorTest.kt`:

```kotlin
package dev.doubletapsleep

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleTapDetectorTest {

    private val detector = DoubleTapDetector(timeoutMs = 300, slopPx = 100)

    @Test
    fun singleTapIsNotDoubleTap() {
        assertFalse(detector.onTap(500, 800, 1_000))
    }

    @Test
    fun secondTapWithinTimeoutAndSlopIsDoubleTap() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(520, 810, 1_200))
    }

    @Test
    fun limitsAreInclusive() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(600, 800, 1_300))
    }

    @Test
    fun lateSecondTapBecomesNewFirstTap() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(500, 800, 1_301))
        assertTrue(detector.onTap(500, 800, 1_500))
    }

    @Test
    fun distantSecondTapBecomesNewFirstTap() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(601, 800, 1_100))
        assertTrue(detector.onTap(601, 800, 1_200))
    }

    @Test
    fun distanceIsMeasuredDiagonally() {
        detector.onTap(500, 800, 1_000)
        assertFalse(detector.onTap(580, 880, 1_100))
    }

    @Test
    fun tripleTapFiresOnlyOnce() {
        detector.onTap(500, 800, 1_000)
        assertTrue(detector.onTap(500, 800, 1_100))
        assertFalse(detector.onTap(500, 800, 1_200))
    }
}
```

- [ ] **Step 2: 失敗を確認する**

```bash
./gradlew testDebugUnitTest --tests 'dev.doubletapsleep.DoubleTapDetectorTest'
```

Expected: `DoubleTapDetector` が未定義のため、コンパイルエラーで失敗する。

- [ ] **Step 3: 判定を実装する**

`app/src/main/java/dev/doubletapsleep/DoubleTapDetector.kt`:

```kotlin
package dev.doubletapsleep

/** 2回のタップがダブルタップかを、時刻と座標だけで判定する。 */
class DoubleTapDetector(
    private val timeoutMs: Long,
    private val slopPx: Int,
) {
    private class Tap(val x: Int, val y: Int, val timeMs: Long)

    private var previous: Tap? = null

    /** 今回のタップでダブルタップが成立したら true。成立後は状態を初期化する。 */
    fun onTap(x: Int, y: Int, timeMs: Long): Boolean {
        val first = previous
        if (first != null && isPair(first, x, y, timeMs)) {
            previous = null
            return true
        }
        previous = Tap(x, y, timeMs)
        return false
    }

    private fun isPair(first: Tap, x: Int, y: Int, timeMs: Long): Boolean {
        if (timeMs - first.timeMs !in 0..timeoutMs) return false
        val dx = (x - first.x).toLong()
        val dy = (y - first.y).toLong()
        return dx * dx + dy * dy <= slopPx.toLong() * slopPx
    }
}
```

- [ ] **Step 4: 成功を確認する**

```bash
./gradlew testDebugUnitTest --tests 'dev.doubletapsleep.DoubleTapDetectorTest'
```

Expected: `BUILD SUCCESSFUL`（7件成功）

- [ ] **Step 5: コミットする**

```bash
git add app/src
git commit -m "feat: ダブルタップの判定を追加する"
```

---

### Task 3: 画面のロック

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/LockAccessibilityService.kt`
- Create: `app/src/main/res/xml/accessibility_service.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`

**Interfaces:**
- Consumes: `DoubleTapDetector.onTap(x: Int, y: Int, timeMs: Long): Boolean`
- Produces: `LockAccessibilityService.lockScreen(): Boolean`（companion object。サービスが無効なら `false`）

- [ ] **Step 1: ユーザー補助サービスを作る**

`app/src/main/res/xml/accessibility_service.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:canRetrieveWindowContent="false"
    android:description="@string/accessibility_description"
    android:settingsActivity="dev.doubletapsleep.SettingsActivity" />
```

`app/src/main/java/dev/doubletapsleep/LockAccessibilityService.kt`:

```kotlin
package dev.doubletapsleep

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/** 画面ロックだけを行う。イベントの購読も画面内容の取得もしない。 */
class LockAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        // 壁紙サービスと同じプロセス・メインスレッドからだけ触る。
        private var instance: LockAccessibilityService? = null

        /** 画面をロックする。サービスが無効、またはOSが拒否したら false。 */
        fun lockScreen(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }
}
```

- [ ] **Step 2: 文言とマニフェストを置き換える**

`app/src/main/res/values/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ダブルタップスリープ</string>
    <string name="wallpaper_label">ダブルタップスリープ</string>
    <string name="accessibility_label">ダブルタップスリープ</string>
    <string name="accessibility_description">ホーム画面の空いている場所を2回タップしたときに、画面をロックするために使います。画面の内容は読み取りません。</string>
</resources>
```

`app/src/main/AndroidManifest.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-feature
        android:name="android.software.live_wallpaper"
        android:required="true" />

    <application
        android:allowBackup="false"
        android:icon="@drawable/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/AppTheme">

        <activity
            android:name=".SettingsActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".TapWallpaperService"
            android:exported="true"
            android:label="@string/wallpaper_label"
            android:permission="android.permission.BIND_WALLPAPER">
            <intent-filter>
                <action android:name="android.service.wallpaper.WallpaperService" />
            </intent-filter>
            <meta-data
                android:name="android.service.wallpaper"
                android:resource="@xml/wallpaper" />
        </service>

        <service
            android:name=".LockAccessibilityService"
            android:exported="false"
            android:label="@string/accessibility_label"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service" />
        </service>
    </application>
</manifest>
```

- [ ] **Step 3: 壁紙サービスから判定とロックを呼ぶ**

次の内容に置き換える。

`app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import android.view.ViewConfiguration

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            draw(holder)
        }

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP && !isPreview &&
                detector.onTap(x, y, SystemClock.uptimeMillis())
            ) {
                val locked = LockAccessibilityService.lockScreen()
                Log.d(TAG, "double tap locked=$locked")
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun draw(holder: SurfaceHolder) {
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
```

- [ ] **Step 4: ビルドとテストを実行する**

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 5: 端末で確認する**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s DoubleTapSleep
```

1. ユーザー補助が無効のまま空き領域をダブルタップする。Expected: `double tap locked=false` が出て、画面は消えない
2. 端末の「設定 → ユーザー補助 → ダブルタップスリープ」を有効にし、もう一度ダブルタップする。Expected: `double tap locked=true` が出て、画面が消える
3. 画面が消えた状態を確認する

```bash
adb shell dumpsys power | grep mWakefulness=
```

Expected: `mWakefulness=Asleep` または `mWakefulness=Dozing`

- [ ] **Step 6: コミットする**

```bash
git add app/src
git commit -m "feat: ダブルタップで画面をロックする"
```

---

### Task 4: 好きな画像の表示

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/CenterCrop.kt`
- Create: `app/src/main/java/dev/doubletapsleep/WallpaperImageStore.kt`
- Create: `app/src/main/res/layout/activity_settings.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`
- Test: `app/src/test/java/dev/doubletapsleep/CenterCropTest.kt`

**Interfaces:**
- Consumes: `DoubleTapDetector`、`LockAccessibilityService.lockScreen(): Boolean`
- Produces: `centerCrop(imageWidth: Int, imageHeight: Int, screenWidth: Int, screenHeight: Int): CropTransform`、`WallpaperImageStore(context: Context)` の `lastModified(): Long`、`load(): Bitmap?`、`save(uri: Uri): Boolean`

- [ ] **Step 1: 失敗するテストを書く**

`app/src/test/java/dev/doubletapsleep/CenterCropTest.kt`:

```kotlin
package dev.doubletapsleep

import org.junit.Assert.assertEquals
import org.junit.Test

class CenterCropTest {

    @Test
    fun sameSizeIsUnchanged() {
        assertEquals(CropTransform(1f, 0f, 0f), centerCrop(1080, 2400, 1080, 2400))
    }

    @Test
    fun wideImageIsCroppedHorizontally() {
        assertEquals(CropTransform(2f, -500f, 0f), centerCrop(1000, 1000, 1000, 2000))
    }

    @Test
    fun tallImageIsCroppedVertically() {
        assertEquals(CropTransform(1f, 0f, -500f), centerCrop(1000, 2000, 1000, 1000))
    }
}
```

- [ ] **Step 2: 失敗を確認する**

```bash
./gradlew testDebugUnitTest --tests 'dev.doubletapsleep.CenterCropTest'
```

Expected: `centerCrop` が未定義のため、コンパイルエラーで失敗する。

- [ ] **Step 3: 配置の計算を実装する**

`app/src/main/java/dev/doubletapsleep/CenterCrop.kt`:

```kotlin
package dev.doubletapsleep

/** 画像を [scale] 倍してから ([dx], [dy]) へ移動して描く。 */
data class CropTransform(val scale: Float, val dx: Float, val dy: Float)

/** 縦横比を保って画面全体を覆い、はみ出す分を中央基準で切り落とす変換を返す。 */
fun centerCrop(
    imageWidth: Int,
    imageHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
): CropTransform {
    val scale = maxOf(
        screenWidth.toFloat() / imageWidth,
        screenHeight.toFloat() / imageHeight,
    )
    return CropTransform(
        scale = scale,
        dx = (screenWidth - imageWidth * scale) / 2f,
        dy = (screenHeight - imageHeight * scale) / 2f,
    )
}
```

- [ ] **Step 4: 成功を確認する**

```bash
./gradlew testDebugUnitTest --tests 'dev.doubletapsleep.CenterCropTest'
```

Expected: `BUILD SUCCESSFUL`（3件成功）

- [ ] **Step 5: 画像の保存と読み込みを作る**

`app/src/main/java/dev/doubletapsleep/WallpaperImageStore.kt`:

```kotlin
package dev.doubletapsleep

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException

/** 壁紙画像をアプリ専用領域に1枚だけ保存する。 */
class WallpaperImageStore(private val context: Context) {

    private val file = File(context.filesDir, "wallpaper.jpg")

    /** 保存済み画像の更新時刻。未保存なら 0。 */
    fun lastModified(): Long = file.lastModified()

    /** 保存済み画像を返す。未保存または破損なら null。 */
    fun load(): Bitmap? = BitmapFactory.decodeFile(file.path)

    /** 画像を縮小して保存する。失敗したら false を返し、以前の画像を残す。時間がかかるのでメインスレッドで呼ばない。 */
    fun save(uri: Uri): Boolean {
        val temp = File(context.filesDir, "wallpaper.tmp")
        return try {
            val bitmap = decode(uri)
            val written = temp.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
            }
            written && temp.renameTo(file)
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        } finally {
            temp.delete()
        }
    }

    private fun decode(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = maxOf(info.size.width, info.size.height)
            if (longSide > MAX_SIDE_PX) {
                val ratio = MAX_SIDE_PX.toFloat() / longSide
                decoder.setTargetSize(
                    (info.size.width * ratio).toInt().coerceAtLeast(1),
                    (info.size.height * ratio).toInt().coerceAtLeast(1),
                )
            }
        }
    }

    private companion object {
        const val MAX_SIDE_PX = 3200
        const val JPEG_QUALITY = 95
    }
}
```

- [ ] **Step 6: 壁紙サービスで画像を描く**

次の内容に置き換える。

`app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import android.view.ViewConfiguration

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )
        private val store = WallpaperImageStore(this@TapWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var image: Bitmap? = null
        private var imageModified = 0L

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            reloadIfChanged()
            draw(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && reloadIfChanged()) draw(surfaceHolder)
        }

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP && !isPreview &&
                detector.onTap(x, y, SystemClock.uptimeMillis())
            ) {
                val locked = LockAccessibilityService.lockScreen()
                Log.d(TAG, "double tap locked=$locked")
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun reloadIfChanged(): Boolean {
            val modified = store.lastModified()
            if (modified == imageModified) return false
            image = store.load()
            imageModified = modified
            return true
        }

        private fun draw(holder: SurfaceHolder) {
            if (!holder.surface.isValid) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
                image?.let { drawImage(canvas, it) }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun drawImage(canvas: Canvas, bitmap: Bitmap) {
            val crop = centerCrop(bitmap.width, bitmap.height, canvas.width, canvas.height)
            val matrix = Matrix().apply {
                setScale(crop.scale, crop.scale)
                postTranslate(crop.dx, crop.dy)
            }
            canvas.drawBitmap(bitmap, matrix, paint)
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
```

- [ ] **Step 7: 設定画面に画像の選択を加える**

次の内容で作成、または置き換える。

`app/src/main/res/layout/activity_settings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:fitsSystemWindows="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:padding="24dp">

        <Button
            android:id="@+id/pick_image"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="@string/pick_image" />

        <Button
            android:id="@+id/set_wallpaper"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="@string/set_wallpaper" />
    </LinearLayout>
</ScrollView>
```

`app/src/main/res/values/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ダブルタップスリープ</string>
    <string name="wallpaper_label">ダブルタップスリープ</string>
    <string name="accessibility_label">ダブルタップスリープ</string>
    <string name="accessibility_description">ホーム画面の空いている場所を2回タップしたときに、画面をロックするために使います。画面の内容は読み取りません。</string>
    <string name="pick_image">画像を選ぶ</string>
    <string name="set_wallpaper">壁紙に設定</string>
    <string name="image_saved">画像を保存しました</string>
    <string name="image_failed">画像を読み込めませんでした</string>
</resources>
```

`app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import kotlin.concurrent.thread

class SettingsActivity : ComponentActivity() {

    private val pickImage = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) saveImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.pick_image).setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        findViewById<View>(R.id.set_wallpaper).setOnClickListener { openWallpaperPreview() }
    }

    private fun saveImage(uri: Uri) {
        val store = WallpaperImageStore(applicationContext)
        thread {
            val saved = store.save(uri)
            runOnUiThread {
                val message = if (saved) R.string.image_saved else R.string.image_failed
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openWallpaperPreview() {
        val component = ComponentName(this, TapWallpaperService::class.java)
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            startActivity(direct)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
```

- [ ] **Step 8: ビルドとテストを実行する**

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 9: 端末で確認する**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. 画像を選ぶ前: 単色の背景が表示される
2. 縦長と横長の画像を1枚ずつ選び、ホームへ戻る: 縦横比を保って画面全体に表示される
3. 画像を変えた後も、空き領域のダブルタップで画面が消える

- [ ] **Step 10: コミットする**

```bash
git add app/src
git commit -m "feat: 選んだ画像を壁紙に表示する"
```

---

### Task 5: 設定状態の表示と案内

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/SetupStatus.kt`
- Modify: `app/src/main/res/layout/activity_settings.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values/themes.xml`
- Modify: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`

**Interfaces:**
- Consumes: `TapWallpaperService`、`LockAccessibilityService`、`WallpaperImageStore.save(uri: Uri): Boolean`
- Produces: `SetupStatus(wallpaperActive: Boolean, accessibilityEnabled: Boolean)`、`SetupStatus.read(context: Context): SetupStatus`

- [ ] **Step 1: 設定状態の読み取りを作る**

`app/src/main/java/dev/doubletapsleep/SetupStatus.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** ダブルタップでスリープするために必要な2つの設定の状態。 */
data class SetupStatus(val wallpaperActive: Boolean, val accessibilityEnabled: Boolean) {

    companion object {
        fun read(context: Context): SetupStatus = SetupStatus(
            wallpaperActive = isWallpaperActive(context),
            accessibilityEnabled = isAccessibilityEnabled(context),
        )

        private fun isWallpaperActive(context: Context): Boolean {
            val current = WallpaperManager.getInstance(context).wallpaperInfo ?: return false
            return current.component == ComponentName(context, TapWallpaperService::class.java)
        }

        // AccessibilityManager の一覧は接続済みのサービスしか含まず、有効にした直後は
        // 「無効」に見える。そのため、ユーザーの設定値を直接読む。
        private fun isAccessibilityEnabled(context: Context): Boolean {
            val target = ComponentName(context, LockAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == target }
        }
    }
}
```

- [ ] **Step 2: 設定画面へ状態と案内を加える**

次の内容に置き換える。

`app/src/main/res/layout/activity_settings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<ScrollView xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:fitsSystemWindows="true">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:padding="24dp">

        <TextView
            android:id="@+id/wallpaper_status"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:textSize="18sp" />

        <TextView
            android:id="@+id/accessibility_status"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="8dp"
            android:layout_marginBottom="24dp"
            android:textSize="18sp" />

        <Button
            android:id="@+id/pick_image"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="@string/pick_image" />

        <Button
            android:id="@+id/set_wallpaper"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="@string/set_wallpaper" />

        <Button
            android:id="@+id/enable_accessibility"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:text="@string/enable_accessibility" />

        <TextView
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:text="@string/accessibility_help" />
    </LinearLayout>
</ScrollView>
```

`app/src/main/res/values/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">ダブルタップスリープ</string>
    <string name="wallpaper_label">ダブルタップスリープ</string>
    <string name="accessibility_label">ダブルタップスリープ</string>
    <string name="accessibility_description">ホーム画面の空いている場所を2回タップしたときに、画面をロックするために使います。画面の内容は読み取りません。</string>
    <string name="pick_image">画像を選ぶ</string>
    <string name="set_wallpaper">壁紙に設定</string>
    <string name="image_saved">画像を保存しました</string>
    <string name="image_failed">画像を読み込めませんでした</string>
    <string name="enable_accessibility">ユーザー補助を開く</string>
    <string name="wallpaper_on">壁紙: 設定済み</string>
    <string name="wallpaper_off">壁紙: 未設定</string>
    <string name="accessibility_on">ユーザー補助: 有効</string>
    <string name="accessibility_off">ユーザー補助: 無効（スリープできません）</string>
    <string name="accessibility_help">ユーザー補助の一覧から「ダブルタップスリープ」を選び、有効にしてください。有効にできないときは、アプリ情報の右上のメニューから「制限付き設定を許可」を選んでから、もう一度試してください。</string>
</resources>
```

`app/src/main/res/values/themes.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="AppTheme" parent="@android:style/Theme.DeviceDefault.Light">
        <item name="android:windowLightStatusBar">true</item>
    </style>
</resources>
```

`app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import kotlin.concurrent.thread

class SettingsActivity : ComponentActivity() {

    private val pickImage = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) saveImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.pick_image).setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
        findViewById<View>(R.id.set_wallpaper).setOnClickListener { openWallpaperPreview() }
        findViewById<View>(R.id.enable_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        val status = SetupStatus.read(this)
        findViewById<TextView>(R.id.wallpaper_status).setText(
            if (status.wallpaperActive) R.string.wallpaper_on else R.string.wallpaper_off,
        )
        findViewById<TextView>(R.id.accessibility_status).setText(
            if (status.accessibilityEnabled) R.string.accessibility_on else R.string.accessibility_off,
        )
    }

    private fun saveImage(uri: Uri) {
        val store = WallpaperImageStore(applicationContext)
        thread {
            val saved = store.save(uri)
            runOnUiThread {
                val message = if (saved) R.string.image_saved else R.string.image_failed
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openWallpaperPreview() {
        val component = ComponentName(this, TapWallpaperService::class.java)
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            startActivity(direct)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
```

- [ ] **Step 3: 画像の色をOSへ伝える**

明るい画像でもホームのアイコン名を読めるようにする。次の内容に置き換える。

`app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`:

```kotlin
package dev.doubletapsleep

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import android.view.ViewConfiguration

class TapWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TapEngine()

    private inner class TapEngine : Engine() {

        private val detector = DoubleTapDetector(
            timeoutMs = DOUBLE_TAP_TIMEOUT_MS,
            slopPx = ViewConfiguration.get(this@TapWallpaperService).scaledDoubleTapSlop,
        )
        private val store = WallpaperImageStore(this@TapWallpaperService)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private var image: Bitmap? = null
        private var imageModified = 0L

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            reloadIfChanged()
            draw(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible && reloadIfChanged()) draw(surfaceHolder)
        }

        /** 画像の明るさと色をOSへ伝える。ホームのアイコン名の文字色などに使われる。 */
        override fun onComputeColors(): WallpaperColors =
            image?.let { WallpaperColors.fromBitmap(it) }
                ?: WallpaperColors(Color.valueOf(FALLBACK_COLOR), null, null)

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP && !isPreview &&
                detector.onTap(x, y, SystemClock.uptimeMillis())
            ) {
                val locked = LockAccessibilityService.lockScreen()
                Log.d(TAG, "double tap locked=$locked")
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun reloadIfChanged(): Boolean {
            val modified = store.lastModified()
            if (modified == imageModified) return false
            image = store.load()
            imageModified = modified
            notifyColorsChanged()
            return true
        }

        private fun draw(holder: SurfaceHolder) {
            if (!holder.surface.isValid) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(FALLBACK_COLOR)
                image?.let { drawImage(canvas, it) }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        private fun drawImage(canvas: Canvas, bitmap: Bitmap) {
            val crop = centerCrop(bitmap.width, bitmap.height, canvas.width, canvas.height)
            val matrix = Matrix().apply {
                setScale(crop.scale, crop.scale)
                postTranslate(crop.dx, crop.dy)
            }
            canvas.drawBitmap(bitmap, matrix, paint)
        }
    }

    private companion object {
        const val TAG = "DoubleTapSleep"
        const val DOUBLE_TAP_TIMEOUT_MS = 300L
        val FALLBACK_COLOR = Color.rgb(27, 42, 65)
    }
}
```

- [ ] **Step 4: ビルドとテストを実行する**

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Expected: `BUILD SUCCESSFUL`

- [ ] **Step 5: 端末で確認する**

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.doubletapsleep/.SettingsActivity
```

1. 別の壁紙に変え、ユーザー補助を無効にして開く: 「壁紙: 未設定」「ユーザー補助: 無効（スリープできません）」と出る
2. 「壁紙に設定」から適用して戻る: 「壁紙: 設定済み」に変わる
3. 「ユーザー補助を開く」から有効にして戻る: 「ユーザー補助: 有効」に変わる
4. ライトとダークの両方で文字が読め、ボタンと時計がシステムバーに重ならず読める
5. 白っぽい画像を選ぶ: ホームのアイコン名が黒に変わり、読める
6. APKを入れ直した直後に開く: ユーザー補助が有効なら「有効」と出る

- [ ] **Step 6: コミットする**

```bash
git add app/src
git commit -m "feat: 設定状態の表示と案内を追加する"
```

---

### Task 6: Pixel実機での受け入れ確認

**Files:**
- Create: `docs/verification/pixel.md`

**Interfaces:**
- Consumes: Task 5までで完成したAPK
- Produces: `docs/verification/pixel.md`（Pixelでの確認結果）

- [ ] **Step 1: APKを入れて初期設定をする**

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

アプリの画面だけを見て、画像の選択、壁紙の設定、ユーザー補助の有効化を終える。壁紙の設定時に「ホーム画面のみ」を選べるかを記録する。

- [ ] **Step 2: 次の項目を確認する**

| 操作 | 期待する結果 |
|---|---|
| 空き領域をダブルタップ（10回） | 10回とも画面が消える |
| 空き領域を1回だけタップ | 消えない |
| アイコンを素早く2回タップ | 消えない |
| ウィジェットを素早く2回タップ | 消えない |
| 左右のスワイプ、上へのスワイプ、長押し | 消えない |
| 別のホームページでダブルタップ | 消える |
| アプリの画面でダブルタップ | 消えない |
| 消えた直後に指紋で解除 | PINを求められずに解除できる |
| 端末を再起動してからダブルタップ | 消える |

- [ ] **Step 3: 反応しない場合だけ、間隔を調整する**

ダブルタップが10回中1回でも反応しなければ、`TapWallpaperService.kt` の `DOUBLE_TAP_TIMEOUT_MS` を `300L` から `400L` に変え、APKを入れ直してStep 2の全項目をやり直す。`400L` でも反応しない回があれば、値をさらに増やさずに原因を調べる。変更した場合は、設計書の「300ミリ秒」も同じ値に直す。

- [ ] **Step 4: 結果を記録する**

`docs/verification/pixel.md` に、確認日、機種、Androidのバージョン、「ホーム画面のみ」を選べたか、最終的な間隔、Step 2の表に「結果」の列を加えたものを書く。

- [ ] **Step 5: コミットする**

```bash
git add docs app/src
git commit -m "docs: Pixel実機の確認結果を記録する"
```

---

### Task 7: Xperia実機での検証

Task 6の全項目が合格してから始める。

**Files:**
- Create: `docs/verification/xperia.md`

**Interfaces:**
- Consumes: Task 6で合格したAPK
- Produces: `docs/verification/xperia.md`（Xperiaでの確認結果と、対応方針）

- [ ] **Step 1: 機種とホームアプリを記録し、APKを入れる**

```bash
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- [ ] **Step 2: 初期設定をして、ダブルタップの通知を確認する**

```bash
adb logcat -s DoubleTapSleep
```

アプリの画面から画像、壁紙、ユーザー補助を設定し、空き領域をダブルタップする。

Expected: `double tap locked=true` が出て、画面が消える。

- [ ] **Step 3: 次の項目を確認する**

| 操作 | 期待する結果 |
|---|---|
| 空き領域をダブルタップ（10回） | 10回とも画面が消える |
| 空き領域を1回だけタップ | 消えない |
| アイコンを素早く2回タップ | 消えない |
| ウィジェットを素早く2回タップ | 消えない |
| 左右のスワイプ、上へのスワイプ、長押し | 消えない |
| 別のホームページでダブルタップ | 消える |
| アプリの画面でダブルタップ | 消えない |
| 消えた直後に指紋で解除 | PINを求められずに解除できる |
| 端末を再起動してからダブルタップ | 消える |

- [ ] **Step 4: 結果と対応方針を記録する**

`docs/verification/xperia.md` に、確認日、機種、Androidのバージョン、ホームアプリの名前、Step 3の表に「結果」の列を加えたものを書く。不合格があれば、次のどちらかを方針として書く。

- ログが出ない: ホームアプリが `COMMAND_TAP` を送っていない。透明ウィジェット方式の追加を別に設計する
- `locked=false` が出る: ユーザー補助の設定状態と、Xperia固有の制限を調べる

- [ ] **Step 5: コミットする**

```bash
git add docs
git commit -m "docs: Xperia実機の確認結果を記録する"
```
