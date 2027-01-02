# ロック画面のダブルタップでスリープする 実装プラン

**Goal:** ロック画面を2回タップすると、選んだ動作に関係なく画面をスリープする。

**Spec:** `docs/superpowers/specs/2027-01-03-lock-screen-sleep-design.md`

**検証コマンド:** `./gradlew testDebugUnitTest lintDebug assembleDebug`

ソースは `app/src/main/java/dev/doubletapsleep/`、テストは `app/src/test/java/dev/doubletapsleep/` に置く。

## Task 1: 2回のタップの判断

**Files:** Modify `DoubleTapDetector.kt`・`TapWallpaperService.kt`、Create `LockScreenTapJudge.kt`・`LockScreenTapJudgeTest.kt`

- [x] **Step 1: 失敗するテストを書く**

```kotlin
class LockScreenTapJudgeTest {
    private var waiting = false
    private val judge = LockScreenTapJudge(
        startWaiting = { waiting = true },
        stopWaiting = { waiting = false },
    )

    @Test fun singleTouchDoesNotWait()            // onTouch(1000) → false
    @Test fun twoTouchesWithinTimeoutWait()       // 1000, 1300 → true
    @Test fun twoTouchesTooFarApartDoNotWait()    // 1000, 1301 → false
    @Test fun thirdTouchCancelsAndStartsOver()    // 1000, 1150, 1300 → false、続けて 1450 → true
    @Test fun clickBetweenTouchesStartsOver()     // 1000, cancel, 1150 → false、続けて 1300 → true
    @Test fun clickAfterPairCancels()             // 1000, 1150, cancel → false、続けて 1300 → false
}
```

- [x] **Step 2: テストが失敗することを確かめる**
- [x] **Step 3: 実装する。** 300ミリ秒の定数を `TapWallpaperService` の companion から `DoubleTapDetector.kt` の最上位の `internal const val DOUBLE_TAP_TIMEOUT_MS = 300L` へ移し、両方から使う

```kotlin
/** ロック画面に触れた時刻から、2回のタップかを判断する。位置はOSから渡されない。 */
internal class LockScreenTapJudge(
    private val startWaiting: () -> Unit,
    private val stopWaiting: () -> Unit,
) {
    private val detector = DoubleTapDetector(timeoutMs = DOUBLE_TAP_TIMEOUT_MS, slopPx = 0)

    /** 続けて触れられたら、前の成立を取り消し、今回を1回目とする。 */
    fun onTouch(timeMs: Long) {
        stopWaiting()
        if (detector.onTap(0, 0, timeMs)) startWaiting()
    }

    /** 部品が押されたときや画面が消えたときに呼び、0回に戻す。 */
    fun cancel() {
        stopWaiting()
        detector.reset()
    }
}
```

成立した後の `DoubleTapDetector` は状態を初期化するので、3回目は自然に新しい1回目になる。

- [x] **Step 4: テストが通ることを確かめる**

## Task 2: 前面の画面の判定

**Files:** Create `LockScreen.kt`・`LockScreenTest.kt`

- [x] **Step 1: 失敗するテストを書く。** 入力画面とみなすID: `element:BouncerContent`、`com.android.systemui:id/pinEntry`、`com.android.systemui:id/simPinEntry`、`com.android.systemui:id/passwordEntry`、`com.android.systemui:id/lockPatternView`、`com.android.systemui:id/keyguard_security_container`。みなさないID: `null`、`element:lockscreen`、`com.android.systemui:id/keyguard_root_view`、`com.android.systemui:id/keyguard_long_press`、`com.android.systemui:id/device_entry_icon_view`、`com.android.systemui:id/notificationShelf`
- [x] **Step 2: 実装する**

```kotlin
/** 前面の画面が、PINなどの入力画面ではないロック画面かを調べる。部品の文字は読まない。 */
internal class LockScreen(private val service: AccessibilityService) {

    /** 画面や部品を読めないときは、入力中かもしれないので false。 */
    fun isShowing(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        return root.packageName == SYSTEM_UI_PACKAGE && hasNoInput(root)
    }

    // 入力中でも isVisibleToUser が false の端末があるため、見えているかは調べない。
    private fun hasNoInput(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword || node.isEditable) return false
        if (isCredentialInputId(node.viewIdResourceName)) return false
        return (0 until node.childCount).all { index ->
            node.getChild(index)?.let(::hasNoInput) ?: false
        }
    }
}

internal const val SYSTEM_UI_PACKAGE = "com.android.systemui"

private val CREDENTIAL_INPUT_IDS =
    listOf("bouncer", "pinentry", "passwordentry", "lockpattern", "keyguard_security")

internal fun isCredentialInputId(id: String?): Boolean =
    id != null && CREDENTIAL_INPUT_IDS.any { id.contains(it, ignoreCase = true) }
```

- [x] **Step 3: テストが通ることを確かめる**

## Task 3: ロック中だけ受け取り、スリープする

**Files:** Create `LockScreenSleeper.kt`・`LockScreenTouchSensor.kt`(重ね表示の部分。実装後に `LockScreenSleeper` から分けた)、Modify `LockAccessibilityService.kt`・`TetherSwitcher.kt`(コメントだけ)

- [x] **Step 1: `LockScreenSleeper` を作る**

公開するのは `start()`・`stop()`・`onEvent(event: AccessibilityEvent)`。すべてメインスレッドで呼ぶ。

```kotlin
internal class LockScreenSleeper(private val service: AccessibilityService) {
    private val windows / keyguard / power          // システムサービス
    private val handler = Handler(Looper.getMainLooper())
    private val confirm = Runnable(::sleepIfLockScreen)
    private val judge = LockScreenTapJudge(
        startWaiting = { if (screen.isShowing()) handler.postDelayed(confirm, CONFIRM_MS) },   // 250L
        stopWaiting = { handler.removeCallbacks(confirm) },
    )
    private val screen = LockScreen(service)
    private var sensor: View? = null
    private var started = false
    private val receiver: BroadcastReceiver
}
```

  - `start()`: `started` なら何もしない。`SCREEN_OFF`・`SCREEN_ON`・`USER_PRESENT` の受信を登録し、画面が消えているかロック中なら `watch()` を呼ぶ。3つともOSだけが送れる通知なので、`RECEIVER_*` の指定は要らない
  - `stop()`: `started` でなければ何もしない。受信を解除し、`unwatch()` を呼ぶ
  - 受信: `SCREEN_OFF` なら `judge.cancel()` と `watch()`。`SCREEN_ON` はロック中なら `watch()`、そうでなければ `unwatch()`。`USER_PRESENT` は `unwatch()`
  - `watch()`: `sensor` があれば何もしない。1×1、`TYPE_ACCESSIBILITY_OVERLAY`、`FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL or FLAG_NOT_TOUCHABLE or FLAG_WATCH_OUTSIDE_TOUCH`、`TRANSLUCENT`、左上の `View` を `tryAddView` で置く。置けたときだけ `sensor` に入れ、`TYPE_VIEW_CLICKED` を `SYSTEM_UI_PACKAGE` から購読する
  - `unwatch()`: `judge.cancel()`。`sensor` があれば外して null にし、購読を戻す(`eventTypes = 0`、`packageNames = null`)
  - 購読の変更: `service.serviceInfo` は切断後に null になるので、null なら何もしない
  - 重ね表示の `onTouchEvent`: `ACTION_OUTSIDE` で、`power.isInteractive` かつ `keyguard.isKeyguardLocked` のときだけ `judge.onTouch(event.eventTime)`。戻り値は false
  - `onEvent`: `TYPE_VIEW_CLICKED` なら `judge.cancel()`
  - `sleepIfLockScreen()`: `isInteractive`・`isKeyguardLocked`・`screen.isShowing()` をこの順で確かめ、満たせば `Log.d(LOG_TAG, "lock screen double tap")` の後に `performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)` を呼ぶ。false なら `service.showMessage(R.string.action_failed)`(重ね表示が使えなければトーストで出す拡張関数)

- [x] **Step 2: `LockAccessibilityService` につなぐ**
  - `private val lockScreen by lazy { LockScreenSleeper(this) }`
  - `onServiceConnected` で `lockScreen.start()`、`disconnect()` で `lockScreen.stop()`、`onAccessibilityEvent` で `event?.let(lockScreen::onEvent)`
  - クラスのコメントを「イベントは、ロック中にロック画面の部品が押されたことだけを [LockScreenSleeper] が受け取る。画面の内容は、[TetherSwitcher] の処理中と、ロック画面のダブルタップを確かめるときだけ読む」に直す。`TetherSwitcher` の「画面を読み取るのは、この処理の間だけで」を「設定画面を読み取るのは、この処理の間だけで」に直す
- [x] **Step 3: 検証コマンドを通す**(録画、写真、テザリングの既存のテストを含む)

## Task 4: 説明

**Files:** Modify `app/src/main/res/values/strings.xml`・`README.md`・`docs/superpowers/specs/2026-12-24-double-tap-sleep-design.md`(構成、動作、プライバシー)

- [x] **Step 1:** `accessibility_description` に、ロック画面のダブルタップでスリープすること、ロック中は触れた時刻、ロック画面の部品が押されたこと、前面の画面の種類を確かめるのに使い、文字は読まず、保存も送信もしないことを足す。今の「画面の内容は…ためだけに読み取ります」は、テザリングの切り替え時とロック画面のダブルタップの確認時に読む、という内容に直す
- [x] **Step 2:** README の冒頭、「仕組み」、「選べる動作」、「動作確認した端末」、「権限とプライバシー」を設計書の「説明の更新」のとおりに直し、「ロック画面」の節を足す。節には、常にスリープであること、壁紙の設定に関係なく動くこと、入力画面や他のアプリの表示中は動かないこと、時計の上でも動くこと、素早い2回のスワイプや、押したことがOSから知らされないボタンの連打で消える場合があること、再起動後は一度解除するまで動かないことを書く

## Task 5: 実機での確認

**Files:** Modify `docs/verification/pixel.md`・`docs/verification/xperia.md`

- [x] **Step 1:** 端末ごとに、画面が消えていてロック中か(使用中でないか)を `dumpsys power`・`dumpsys window policy` で確かめてから行う。画面を替える操作の直前にも確かめ、利用者が使い始めていたら中止する。使用中なら行わず、未確認と書く。`uiautomator dump` と `am force-stop` はユーザー補助サービスを止めるので使わない。端末の設定は、動作の選択を含めて元に戻す
- [x] **Step 2:** `adb install -r` で上書きし、`dumpsys accessibility` でサービスの接続を確かめる。署名が合わなければアンインストールせず、未確認と書く。Pixel には OS の同じ機能があるので、`settings get secure double_tap_to_sleep` の値を控える(変えない)
- [x] **Step 3:** 設計書の「テスト」の実機の項目を `adb shell input` と `dumpsys power`・`dumpsys window`・ログで確かめる。1回の起動で2回タップを送り、確認の間だけ、触れた時刻を `Log.d` に出すビルドを使う(終わったらログを消したビルドに入れ直す)。「消える」項目は `lock screen double tap` のログが出たこと、「消えない」項目は2回のタッチが届き、間隔が狙いどおりだったことも合格の条件にする。端末の解除が要る項目は利用者が解除したときだけ行い、できなければ未確認と書く。PIN の入力は、ロックアウトを避けるため2桁だけ押して取り消す
- [x] **Step 4:** 結果を、確認した項目と未確認の項目に分けて書く

## 気をつける知見

- L-001: スリープの成否を見て、失敗なら知らせる(Task 3)
- L-002: 画面や子の部品を読めないことを「入力画面でない」と扱わない(Task 2)
- L-059: 入力画面のIDは実機で確かめる(Task 5)
- L-096・L-108: 受信、重ね表示、待ち時間、購読を `stop()` で残さず片付ける(Task 3)
- L-591: README とコメントの古い説明を残さない(Task 3・4)
- L-8131: 重ね表示は `tryAddView` で置く(Task 3)
- L-8420・L-8438: 端末の状態を確かめてから操作し、設定を戻す(Task 5)
