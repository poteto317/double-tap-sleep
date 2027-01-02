# 「写真を撮影」の追加 実装プラン

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** ダブルタップで、プレビューを出さずに背面カメラで1枚撮影し、端末に保存する動作を足す。

**Architecture:** 壁紙の `ActionRunner` が透明な `PhotoActivity` を開く。`PhotoActivity` は `PhotoShooter`（Camera2）でJPEGのバイト列を受け取り、`PhotoStore`（MediaStore）に渡してすぐに閉じる。向きの計算と撮影してよいかの判定は、Androidの処理から切り離した関数にしてテストする。

**Tech Stack:** Kotlin、Android（minSdk 28、targetSdk 37）、Camera2、MediaStore、JUnit 4

**Spec:** [設計書](../specs/2027-01-02-take-photo-design.md)

## Global Constraints

- 依存を足さない
- 「カメラを起動」の表示名、保存値 `camera`、動作を変えない。ほかの保存値も変えない
- 新しい保存値は `take_photo`
- 文は `strings.xml` に置く: `action_take_photo` =「写真を撮影」、`photo_saved` =「写真を保存しました」、`photo_failed` =「撮影できませんでした」、`photo_save_failed` =「写真を保存できませんでした」、`need_photo_permission` =「ダブルタップスリープの権限の設定で、写真の撮影に必要な許可をしてください」
- lintの警告を、変更前に `./gradlew lintDebug` で控えた5件から増やさない
- 捕まえた例外は `LOG_TAG` でログに残す。例外で落ちると壁紙まで解除される
- このプランの途中ではコミットしない。レビューの後に責務ごとにコミットする

気をつける知見: L-001（成否を見て表示する）、L-004（自分が足したものだけを消す）、L-143（捕まえた例外を記録する）、L-435（閉じた後に完了する非同期の作成）、L-8330（途中で向きが変わる）、L-8435（どの終わり方でもカメラを放す）、L-8438（使用中の端末）

## Review Focus

- カメラが開く前に画面が隠れる: 開いた直後に閉じ、カメラを握り続けない（Task 3。コードの照合）
- ほかのアプリがカメラを使用中、または途中で奪われる: 「撮影できませんでした」と出て、透明な画面が残らない（Task 3。コードの照合）
- 暗い場所などでピントが合わない: 2秒で撮影する（Task 2のテストで、合わない状態が「待つ」になることを確かめる。時間切れはコードの照合）
- 撮影中に端末を回す: 撮影が切れず、撮影した時点の持ち方で向きが決まる（Task 4。`configChanges` の照合）
- 許可の画面で拒否する、「今回のみ」で許可して後で失効する: 落ちずに、許可を求める文が出る（Task 5と6）

---

### Task 1: 動作をメニューに足す

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/DoubleTapAction.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/dev/doubletapsleep/DoubleTapActionTest.kt`

**Interfaces:**
- Produces: `DoubleTapAction.TAKE_PHOTO`（key `"take_photo"`、label `R.string.action_take_photo`）

- [x] **Step 1:** `savedKeysNeverChange` に `DoubleTapAction.TAKE_PHOTO to "take_photo"` を、`declarationOrderMatchesMenuOrder` の `CAMERA` の次に `TAKE_PHOTO` を足す
- [x] **Step 2:** `./gradlew testDebugUnitTest` が `TAKE_PHOTO` が無いためのコンパイルエラーで失敗することを確かめる
- [x] **Step 3:** 列挙の `CAMERA` の次に `TAKE_PHOTO` を、`strings.xml` に Global Constraints の5つの文を足す。`ActionRunner.run` の `when` が網羅されるよう、Task 5 の分岐を入れるまでビルドは通らない

### Task 2: 向きの計算と、撮影してよいかの判定

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/PhotoOrientation.kt`
- Create: `app/src/main/java/dev/doubletapsleep/IsReadyToShoot.kt`
- Test: `app/src/test/java/dev/doubletapsleep/PhotoOrientationTest.kt`
- Test: `app/src/test/java/dev/doubletapsleep/IsReadyToShootTest.kt`

**Interfaces:**
- Produces:
  - `fun photoOrientation(sensorOrientation: Int, deviceDegrees: Int): Int` — 背面カメラの `JPEG_ORIENTATION`。`deviceDegrees` は自然な向きから時計回りに回した角度（0〜359）で、最も近い90度の倍数に丸める
  - `fun deviceDegreesOf(displayRotation: Int): Int` — `Surface.ROTATION_*` から端末の角度。画面の回転は端末の回転と逆向きなので `(360 - rotation * 90) % 360`
  - `fun isReadyToShoot(hasAutofocus: Boolean, af: Int?, ae: Int?, awb: Int?): Boolean`

- [x] **Step 1:** 失敗するテストを書く

```kotlin
// PhotoOrientationTest
assertEquals(90, photoOrientation(90, 0))
assertEquals(180, photoOrientation(90, 90))
assertEquals(270, photoOrientation(90, 180))
assertEquals(0, photoOrientation(90, 270))
assertEquals(90, photoOrientation(90, 44))   // 少し傾けただけなら縦のまま
assertEquals(180, photoOrientation(90, 46))
assertEquals(90, photoOrientation(90, 359))
assertEquals(listOf(0, 270, 180, 90), (0..3).map(::deviceDegreesOf))  // ROTATION_0〜270

// IsReadyToShootTest(FOCUSED = AF_STATE_PASSIVE_FOCUSED など、CaptureResult の定数を使う)
assertTrue(isReadyToShoot(true, FOCUSED, AE_CONVERGED, AWB_CONVERGED))
assertTrue(isReadyToShoot(true, FOCUSED, AE_FLASH_REQUIRED, AWB_CONVERGED)) // 暗くてもフラッシュは使わない
assertFalse(isReadyToShoot(true, AF_INACTIVE, AE_CONVERGED, AWB_CONVERGED))
assertFalse(isReadyToShoot(true, AF_PASSIVE_SCAN, AE_CONVERGED, AWB_CONVERGED))
assertFalse(isReadyToShoot(true, AF_PASSIVE_UNFOCUSED, AE_CONVERGED, AWB_CONVERGED))
assertFalse(isReadyToShoot(true, FOCUSED, AE_SEARCHING, AWB_CONVERGED))
assertFalse(isReadyToShoot(true, FOCUSED, AE_CONVERGED, AWB_SEARCHING))
assertTrue(isReadyToShoot(false, AF_INACTIVE, AE_CONVERGED, AWB_CONVERGED))
assertTrue(isReadyToShoot(true, FOCUSED, null, null)) // 状態を報告しないカメラでは待たない
```

- [x] **Step 2:** 3つの関数を実装する。`null` の状態は「報告しない」とみなして待たない。テストは Task 5 の後にまとめて通す

### Task 3: 撮影と保存

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/FindBackCamera.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/Flashlight.kt`
- Create: `app/src/main/java/dev/doubletapsleep/PhotoShooter.kt`
- Create: `app/src/main/java/dev/doubletapsleep/PhotoStore.kt`

**Interfaces:**
- Consumes: Task 2 の `isReadyToShoot`
- Produces:
  - `fun CameraManager.findBackCamera(accepts: (CameraCharacteristics) -> Boolean = { true }): String?` — `Flashlight.findCamera` の中身と例外の扱いを移す。`Flashlight` は `findBackCamera { it[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }` を使う
  - `class PhotoShooter(context: Context, orientation: (sensorOrientation: Int) -> Int, onShutter: () -> Unit, onResult: (ByteArray?) -> Unit)` と `fun start()`、`fun cancel()`。メインスレッドから使い、`onShutter` と `onResult` もメインスレッドで呼ぶ。`onResult` は1回だけで、失敗と中止は `null`。`orientation` は撮影する瞬間に呼ぶ
  - `class PhotoStore(context: Context)` と `fun save(jpeg: ByteArray, onSaved: (Boolean) -> Unit)`。プロセスに1つの保存用スレッドで順に保存し、`onSaved` も同じスレッドで呼ぶ

- [x] **Step 1:** `findBackCamera` を切り出し、`Flashlight` を置き換える
- [x] **Step 2:** `PhotoShooter` を書く
  - `start`: 8秒の時間切れを仕掛け、背面カメラを開く。`CameraAccessException`、`SecurityException`、`IllegalArgumentException` は失敗
  - 出力は2つ。JPEGの最大の大きさの `ImageReader`（1枚）と、640x480以上で最も小さいYUV（無ければ最大のもの）の `ImageReader`（2枚）。YUVは届くたびに捨てる
  - 繰り返しの要求は `TEMPLATE_PREVIEW`、YUVだけ。結果が `isReadyToShoot` を満たすか、2秒たったら、1回だけ撮影する
  - 撮影の要求は `TEMPLATE_STILL_CAPTURE`、JPEGだけ。両方の要求で、ピントは対応していれば `CONTINUOUS_PICTURE`、明るさは `CONTROL_AE_MODE_ON`、`FLASH_MODE_OFF`。撮影は `JPEG_QUALITY` 95 と `JPEG_ORIENTATION`
  - JPEGが届いたら、バイト列を取り出してから終了処理に渡す
  - 成功、切断、エラー、設定の失敗、撮影の失敗、時間切れ、中止は、すべて同じ終了処理を通す。終了処理は2回目以降は何もせず、待ちの取り消し、カメラと2つの `ImageReader` を閉じること、`onResult` をこの順に行う
  - 終了した後に届いた `onOpened` では、渡されたカメラを閉じるだけにする。終了した後のほかの通知は無視する。開いた後の特性の読み取り、セッションの作成、繰り返しの要求、撮影の要求での `CameraAccessException`、`IllegalStateException`、`IllegalArgumentException` は失敗にする
- [x] **Step 3:** `PhotoStore` を書く
  - `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` に、`DISPLAY_NAME` = `PHOTO_yyyyMMdd_HHmmss_SSS.jpg`、`MIME_TYPE` = `image/jpeg`、`DATE_TAKEN` = 今の時刻で足す。Android 10以上では `RELATIVE_PATH` = `DCIM/Camera` と `IS_PENDING` = 1 も付け、書き終わったら0にする
  - 足せない、書けない、公開の更新が1件でないときは失敗とし、足した記録を消して `false`。消すときの失敗もログに残すだけにする
  - 捕まえる例外: `IOException` と `RuntimeException`（データベースの例外を含む）
  - Android 9 では、書き終わった後に `MediaScannerConnection.scanFile` で読み取らせる

### Task 4: 透明な画面

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/PhotoActivity.kt`
- Create: `app/src/main/java/dev/doubletapsleep/DeviceTilt.kt`（端末の角度。センサーと画面の回転の使い分けを持つ）
- Create: `app/src/main/java/dev/doubletapsleep/ShowMessage.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: Task 2 の `photoOrientation`、`deviceDegreesOf`、Task 3 の `PhotoShooter`、`PhotoStore`
- Produces: `class PhotoActivity : Activity()`、`fun Context.showMessage(message: Int)`（ユーザー補助の重ね表示。使えなければトースト。メインスレッドから呼ぶ）

- [x] **Step 1:** `ActionRunner.show` の中身を `Context.showMessage` に移す
- [x] **Step 2:** `PhotoActivity` を書く。`onResume` の初回だけ撮影を始める。傾きのセンサーは `onStart` で始め、`onStop` で止める。端末の角度はセンサーの最新の値を使い、まだ届いていないか `ORIENTATION_UNKNOWN` なら `deviceDegreesOf(画面の回転)` を使う。`onStop` では `PhotoShooter.cancel()` も呼ぶ。`onResult` では、`null` なら `photo_failed` を出し、画像なら `applicationContext` で保存を頼み、どちらも `finish()` する。保存の結果は、メインスレッドに戻して `photo_saved` か `photo_save_failed` を出す
- [x] **Step 3:** シャッター音は `MediaActionSound` を先に読み込み、`onShutter` で鳴らす。画面を閉じても音が途切れないよう、`onDestroy` の1秒後に放す
- [x] **Step 4:** マニフェストに `CAMERA`、`WRITE_EXTERNAL_STORAGE`（`maxSdkVersion="28"`）、`android.hardware.camera` と `android.hardware.camera.autofocus` の `uses-feature`（`required="false"`）を足す。`PhotoActivity` は `AssistActivity` と同じ属性で、テーマだけは `themes.xml` に足す `TransparentTheme`（上下の帯と背景が透明で、開閉の動きが無い）にし、`configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation|uiMode"` を足す。画面の向きは `AssistActivity` と同じく指定しない（指定するとlintの警告が増える）。開いてもホーム画面の向きが変わらないことは、Task 6 で確かめる

### Task 5: 許可と実行

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/PhotoPermission.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/ActionPicker.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/ActionRunner.kt`

**Interfaces:**
- Produces: `object PhotoPermission { val names: List<String>; fun isGranted(context: Context): Boolean }` — `names` は `CAMERA` と、Android 9 では `WRITE_EXTERNAL_STORAGE`

- [x] **Step 1:** `ActionPicker.save` で、通知の許可（Android 13以上）と、`TAKE_PHOTO` のときの `PhotoPermission.names` を1つの配列にして求める。空なら求めない
- [x] **Step 2:** `ActionRunner` に `TAKE_PHOTO` を足す。許可が無ければ `need_photo_permission`、あれば `PhotoActivity` を `AssistActivity` と同じフラグで `open` する
- [x] **Step 3:** `./gradlew testDebugUnitTest assembleDebug lintDebug` が成功し、lintの警告が変更前から増えないことを確かめる

### Task 6: 説明と実機の確認

**Files:**
- Modify: `README.md`
- Modify: `docs/verification/pixel.md`

- [x] **Step 1:** README の「選べる動作」の表の「カメラを起動」の次に「写真を撮影 | ユーザー補助、カメラ（Android 9 ではストレージも）」を足す。表の後に、保存先、シャッター音、緑色の印、画質、撮影までの間があることを書く。「権限とプライバシー」に、カメラは「写真を撮影」だけに使い、写真は端末に保存するだけで送信しないこと、許可を「今回のみ」にすると後で再び必要になることを書く
- [x] **Step 2:** 設計書の「検証」4 の項目を、3 の決まりを守って実機で行い、結果を `docs/verification/pixel.md` の末尾に足す。端末がロックされている、または利用者が使っているときは操作しない。確かめられなかった項目は未確認と書く
