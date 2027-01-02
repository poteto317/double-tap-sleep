# 動作の選択メニューの順番を変える 実装プラン

**Goal:** 選択メニューを、設計書の表の順に並べる。

**Spec:** `docs/superpowers/specs/2027-01-02-action-menu-order-design.md`

## Task 1: 宣言順を変える

**Files:**
- Modify: `app/src/test/java/dev/doubletapsleep/DoubleTapActionTest.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/DoubleTapAction.kt`

- [ ] **Step 1: 失敗するテストを足す**

```kotlin
    @Test
    fun declarationOrderMatchesMenuOrder() {
        val expected = listOf(
            DoubleTapAction.SLEEP,
            DoubleTapAction.ASSISTANT,
            DoubleTapAction.TETHERING,
            DoubleTapAction.AUTO_ROTATE,
            DoubleTapAction.FLASHLIGHT,
            DoubleTapAction.LAUNCH_APP,
            DoubleTapAction.CAMERA,
            DoubleTapAction.VOLUME_PANEL,
            DoubleTapAction.SCREENSHOT,
        )
        assertEquals(expected, DoubleTapAction.entries.toList())
    }
```

- [ ] **Step 2: `./gradlew testDebugUnitTest` を実行し、足したテストが失敗することを確かめる**
- [ ] **Step 3: 列挙の定数を次の順に並べ替える**（`key` と `label` は変えない。`TETHERING` のコメントは定数と一緒に移す）

```kotlin
    SLEEP("sleep", R.string.action_sleep),
    ASSISTANT("assistant", R.string.action_assistant),
    // 値は名前と違うが、変えると保存済みの選択が失われる。
    TETHERING("tether_settings", R.string.action_tethering),
    AUTO_ROTATE("auto_rotate", R.string.action_auto_rotate),
    FLASHLIGHT("flashlight", R.string.action_flashlight),
    LAUNCH_APP("launch_app", R.string.action_launch_app),
    CAMERA("camera", R.string.action_camera),
    VOLUME_PANEL("volume_panel", R.string.action_volume_panel),
    SCREENSHOT("screenshot", R.string.action_screenshot),
    ;
```

- [ ] **Step 4: `./gradlew testDebugUnitTest assembleDebug` が通ることを確かめる**

## Task 2: README の表を同じ順にする

**Files:**
- Modify: `README.md`（「選べる動作」の表）

- [ ] **Step 1: 表の行を、画面をスリープ、アシスタント、テザリング、自動回転、ライト、アプリ、カメラ、音量、スクリーンショットの順に並べ替える**（各行の内容は変えない）

## 気をつける知見

- L-1053: 列挙の宣言順と画面の順を取り違えない（この列挙は「設定画面には宣言順に並ぶ」と定めている）。
- L-8551: 同じ一覧を出す場所の順をそろえる（画面はメニュー 1 か所。README の表もそろえる）。
