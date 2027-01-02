# 「動画の撮影を開始/停止」の追加 実装プラン

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** ダブルタップで、プレビューを出さずに背面カメラの録画を始め、もう一度のダブルタップか通知で止めて保存する。

**Architecture:** `ActionRunner` が透明な `VideoActivity` を開き、前面にいる間に `VideoService`（フォアグラウンドサービス）を始めて閉じる。サービスが `VideoRecorder`（Camera2 と `MediaRecorder`）で録画する。`MediaStore` の扱いは `PhotoStore` から `CameraRoll` に切り出して共通にする。

**Tech Stack:** Kotlin、Android（minSdk 28、targetSdk 37）、Camera2、MediaRecorder、MediaStore、JUnit 4

**Spec:** [設計書](../specs/2027-01-02-record-video-design.md)

## Global Constraints

- 依存を足さない
- 今ある動作の表示名、保存値、動作を変えない。新しい保存値は `record_video`
- 文は `strings.xml` に置く: `action_record_video` =「動画の撮影を開始/停止」、`video_started` =「録画を始めました」、`video_saved` =「動画を保存しました」、`video_cut_short` =「録画が途中で止まりました。そこまでの動画を保存しました」、`video_failed` =「録画できませんでした」、`video_save_failed` =「動画を保存できませんでした」、`need_video_permission` =「ダブルタップスリープの権限の設定で、動画の撮影に必要な許可をしてください」、`video_recording` =「録画中」、`video_stop` =「停止」
- lintの警告を、変更前の5件から増やさない
- 捕まえた例外は `LOG_TAG` でログに残す。例外で落ちると壁紙まで解除される
- このプランの途中ではコミットしない。レビューの後に責務ごとにコミットする

気をつける知見: L-001（成否を見て表示する）、L-004（自分が足したものだけを消す）、L-143（捕まえた例外を記録する）、L-435（閉じた後に完了する非同期の作成）、L-591（既存の説明に例外が生まれる）、L-8435（どの終わり方でもカメラを放す）、L-8438（使用中の端末）、L-8782（プロセスをまたぐ例外）、L-8784（古いOSで省いた処理）

## Review Focus

- 始めた直後に止める: 映像が無ければファイルを消し、「録画できませんでした」と出る（Task 2、Task 5で確認）
- カメラが開く前に止める: 開いた直後に閉じ、カメラを握り続けない（Task 2。コードの照合）
- 録画中にほかのアプリがカメラを使う: そこまでを保存する（Task 5で確認）
- 停止の処理中にもう一度ダブルタップする: 2回目は何もしない。新しい録画も始めない（Task 3。コードの照合）
- `startForeground` が失敗する: 落ちずに文を出し、透明な画面が残らない（Task 3。コードの照合）

---

### Task 1: 保存と許可を、動画でも使える形にする

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/CameraRoll.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/PhotoStore.kt`
- Rename: `PhotoPermission.kt` → `CapturePermission.kt`
- Modify: `ActionRunner.kt`、`ActionPicker.kt`（許可の呼び出し）

**Interfaces:**
- Produces:
  - `class CameraRoll(context: Context)`: `fun add(type: CaptureType): Uri`（失敗は `IOException`）、`fun publish(uri: Uri)`（失敗は `IOException`）、`fun discard(uri: Uri)`（例外を出さずログに残す）。3つとも裏のスレッドから呼ぶ。`add` と `publish` は、OSから届く `RuntimeException` も出しうる
  - `enum class CaptureType(val collection: Uri, val mimeType: String, val extension: String)`: `PHOTO`（画像、`image/jpeg`、`jpg`）と `VIDEO`（動画、`video/mp4`、`mp4`）。列挙名をファイル名の先頭に使う
  - `enum class CapturePermission`: `val names: List<String>`、`fun isGranted(context: Context): Boolean`。写真用の `PHOTO` と動画用の `VIDEO`（`PHOTO` の許可と `RECORD_AUDIO`）

- [x] **Step 1:** `PhotoStore` から `newPhoto`、`publish`、`scan`、`discard` の中身を `CameraRoll` に移す。列の名前は画像と動画で共通の `MediaStore.MediaColumns` を使う。写真のファイル名、保存先、失敗の扱いは変えない
- [x] **Step 2:** `CapturePermission` に改名し、写真の呼び出しを `CapturePermission.PHOTO` にする
- [x] **Step 3:** `./gradlew testDebugUnitTest assembleDebug` が成功する

### Task 2: 録画

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/VideoRecorder.kt`
- Create: `VideoSize.kt`（サイズの選択）、`Mp4Output.kt`（音声・映像とファイルの接続）、`VideoRecording.kt`（録画と公開の成否）
- Modify: `app/src/main/java/dev/doubletapsleep/DeviceTilt.kt`（録画のスレッドから読むので `@Volatile` を付け、1回だけ読んだ値で判定と返却を行う）

**Interfaces:**
- Consumes: Task 1 の `CameraRoll`、今ある `findBackCamera`
- Produces:
  - `enum class VideoResult { SAVED, CUT_SHORT, FAILED, NOT_SAVED }`
  - `class VideoRecorder(context: Context, orientation: (sensorOrientation: Int) -> Int, onStarted: () -> Unit, onResult: (VideoResult) -> Unit)` と `fun start()`、`fun stop()`。メインスレッドから呼んですぐ戻る。`onStarted` は多くて1回、`onResult` は必ず1回、どちらもメインスレッドで呼ぶ。`orientation` は録画のスレッドで、カメラが開いたときに呼ぶ

- [x] **Step 1:** 録画専用の `HandlerThread` を `companion object` に1本置く。以下はすべてこのスレッドで行う
- [x] **Step 2:** `start`: 8秒の時間切れを仕掛け、背面カメラを開く。開いたら、`CameraRoll.add` でファイルを作り、`MediaRecorder` を準備し、その `surface` だけを出力にしたセッションを作る。設定できたら `TEMPLATE_RECORD` の繰り返しの要求を出し、`MediaRecorder.start` を呼ぶ。呼ぶ前と戻った後に期限と停止要求を確認し、有効なときだけ時間切れを取り消して `onStarted` を呼ぶ。期限切れや取り消しなら録画を止めてファイルを破棄する
  - 音声は `CAMCORDER`、AAC、48kHz、2チャンネル、192kbps。映像は設計書のとおり。Android 12 以上では `MediaRecorder(context)` を使う
- [x] **Step 3:** 終了処理を1つにまとめ、2回目以降は何もしない。順番は、待ちの取り消し、録画中なら `MediaRecorder.stop`、`release`、カメラを閉じる、ファイルを閉じる、公開または取り消し、`onResult`
  - `stop()` と、途中の切断・エラー・大きさの上限は、録画中なら保存へ進む。利用者の停止は `SAVED`、それ以外は `CUT_SHORT`
  - 録画が始まる前のどの失敗と停止も `FAILED`。`MediaRecorder.stop` が例外を出したときも、ファイルを消して `FAILED`
  - 公開の失敗は、ファイルを消して `NOT_SAVED`
  - 終了した後の `onOpened`、`onDisconnected`、`onError` では、渡されたカメラを閉じる。`onConfigured` も終了後ならセッションを閉じ、録画を始めない
- [x] **Step 4:** カメラ、`MediaRecorder`、`MediaStore` の操作は、`CameraAccessException`、`IOException`、`RuntimeException` を捕まえて終了処理に渡す。終了処理内は操作ごとに例外を記録し、残りの解放と `onResult` を続ける

### Task 3: サービスと透明な画面

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/VideoService.kt`
- Create: `app/src/main/java/dev/doubletapsleep/VideoActivity.kt`
- Create: `VideoRequests.kt`（開始・停止要求の対応付け）、`VideoNotification.kt`（停止ボタン付きの通知）、`VideoFeedback.kt`（開始・終了時の音と文）
- Create: `app/src/main/res/drawable/ic_video.xml`（通知の白いアイコン）
- Modify: `app/src/main/AndroidManifest.xml`、`app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: Task 2 の `VideoRecorder`、今ある `DeviceTilt`、`photoOrientation`、`showMessage`
- Produces: `class VideoService : Service()` の `companion` に `fun start(activity: Activity, id: String): Boolean`（始められなければ `false`）、`fun stop(): Boolean`（動いていなければ `false`。停止の処理中は何もせず `true`）。`VideoRequests` が画面を閉じる処理を受け取り、成功時も失敗時も1回だけ呼ぶ

- [x] **Step 1:** `VideoService`: 最初の開始の要求で、通知のチャンネル「録画中」を `IMPORTANCE_LOW`（音なし）で作り、`startForeground(id, notification)` を呼ぶ（種類はマニフェストのものが使われる）。`IllegalStateException` と `SecurityException` は `video_failed` を出して終える。成功したら `DeviceTilt` を始め、`VideoRecorder` で録画する。録画中に届いた開始の要求は無視する。結果が出たら通知を消してサービスの終了を要求し、音と文で結果を伝える。`onDestroy` で `DeviceTilt` を止める。戻り値は `START_NOT_STICKY`
- [x] **Step 2:** 通知の「停止」は、自分のサービスへの `PendingIntent.getService`（`FLAG_IMMUTABLE`、停止を表す `action`）で、通知本体からも `stop()` と同じ処理を呼ぶ。録画の開始要求ごとに識別子を持ち、古い通知や取り消した要求では次の録画を操作しない（L-093、L-8416）。Android 12以上では通知の表示を遅らせない
- [x] **Step 3:** 開始音と停止音は `MediaActionSound` の `START_VIDEO_RECORDING` と `STOP_VIDEO_RECORDING`。`onStarted` で開始音を鳴らして `video_started` を出す。停止音は `SAVED` と `CUT_SHORT` のときに鳴らす。音や文の表示が失敗してもサービスを終了できるようにする。`onDestroy` の1秒後に音の再生用の資源を放す
- [x] **Step 4:** `VideoActivity`: ダブルタップ時に開始を予約し、`onResume` の初回に `VideoService.start(this, id)`。`false` なら `video_failed` を出して閉じる。3秒たったとき、`onStop`、作り直されたとき（`savedInstanceState` があるとき）も閉じる
- [x] **Step 5:** マニフェストに設計書の「許可」のものと、`VideoActivity`（`PhotoActivity` と同じ属性）、`VideoService`（`exported="false"`、`foregroundServiceType="camera|microphone"`）を足す。`POST_NOTIFICATIONS`（「通知は出さない」）、`CAMERA`（「写真を撮影」だけ）、`WRITE_EXTERNAL_STORAGE`（写真の保存）の今のコメントも、録画を含む説明に直す

### Task 4: 動作として足す

**Files:**
- Modify: `DoubleTapAction.kt`、`ActionRunner.kt`、`ActionPicker.kt`、`TapWallpaperService.kt`
- Create: `VideoTapGuard.kt`
- Test: `app/src/test/java/dev/doubletapsleep/DoubleTapActionTest.kt`、`VideoTapGuardTest.kt`

- [x] **Step 1:** テストの保存値と順番に、`TAKE_PHOTO` の次の `RECORD_VIDEO`（`record_video`）を足し、コンパイルエラーで失敗することを確かめる
- [x] **Step 2:** 列挙に足す。`ActionPicker` は `CapturePermission.VIDEO.names` を求める。`ActionRunner.run` は、先頭で `VideoService.stop()` が `true` なら終わる。開始時は `VideoTapGuard` で2回分のタッチと通知を照合する。`RECORD_VIDEO` は、許可が無ければ `need_video_permission`、あれば `VideoActivity` を `tryOpenTransparent` で開く
- [x] **Step 3:** `./gradlew testDebugUnitTest assembleDebug lintDebug` が成功し、lintの警告が5件のまま

### Task 5: 説明と実機の確認

**Files:**
- Modify: `README.md`、`docs/superpowers/specs/2026-12-24-double-tap-sleep-design.md`、`docs/verification/pixel.md`

- [x] **Step 1:** README: 動作の表（許可は「ユーザー補助（開始だけ）、カメラ、マイク（Android 9 ではストレージも）」）、止め方、保存先、約4GBの上限、通話などで音が入らないことがあること、「マイクへのアクセス」がオフのとき、プロセスごと終わると残らないこと、録画中のダブルタップは必ず停止になること。「権限とプライバシー」は、カメラの用途、マイク、「通知は送りません」という今の説明を直す
- [x] **Step 2:** 全体の設計書の部品、異常時の動作、プライバシーに足す
- [x] **Step 3:** 設計書の「検証」3 のうち、実機で行えた範囲を `docs/verification/pixel.md` の末尾に書く。開始時と保存時の文は自動テストで確認し、実機で目視できなかった項目には未確認と書く
