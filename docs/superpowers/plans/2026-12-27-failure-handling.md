# 失敗したときの動作の修正 実装プラン

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 失敗したときに落ちず、画像を壊さず、正しい案内が出るようにする。

**Architecture:** 画像の保存は、プロセスに1つの順番待ちで1つずつ行う。画面を開く処理は、失敗を真偽値で返す `tryStartActivity` に寄せ、画面から使うときに短い文を出す関数を1つ足す。

**Tech Stack:** Kotlin、Android（minSdk 28、targetSdk 37）、androidx.activity 1.13.1、JUnit 4

**Spec:** [設計書](../specs/2026-12-27-failure-handling-design.md)

## Global Constraints

- 成功したときの動作と、保存済みの設定（`sleep` などの値、`wallpaper.jpg`）を変えない
- 依存を足さない
- 新しい文は `strings.xml` に置く: `action_failed` = 「操作できませんでした」
- lintの警告は5件から増やさない
- コミットは、レビューの後にまとめて、責務ごとに行う（このプランの途中ではコミットしない）
- 実機の操作の前に毎回、前面のアプリ（`dumpsys window` の `mCurrentFocus`）を読み、ホーム、本アプリ、直前の自分の操作で開いたはずの画面（許可、画像の選択、壁紙のプレビュー、ユーザー補助の設定）のどれかでなければ、何もせずに止める。2回のタップは、1回の確認の後にまとめて送ってよい。スリープの確認は最後に行う。Xperiaには触れない

気をつける知見: L-8273（背面のトーストの抑止）、L-143（捕まえた例外を記録する）、L-8438（使用中の端末）

## Review Focus

- 許可の画面を拒否で閉じる: 壁紙のプレビューが開く（Task 5で確認）
- 「壁紙に設定」を続けて2回押す: 落ちない（Task 5で確認）
- 1枚目が読めない画像で、2枚目が正しい画像: 2枚目が残り、結果の文は1枚ごとに出る（コードの照合）
- 保存の途中で設定画面を閉じる: 保存は最後まで進み、落ちない（コードの照合。これまでと同じ）
- Android 12以下: 許可を尋ねずにプレビューが開く（コードの照合）

---

### Task 1: 画像を1つずつ保存する

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/WallpaperImageStore.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`

**Interfaces:**
- Produces: `fun WallpaperImageStore.save(uri: Uri, onSaved: (Boolean) -> Unit)`。`onSaved` は保存用のスレッドで呼ぶ

- [x] **Step 1:** 今の `save(uri): Boolean` を `private fun saveNow(uri: Uri): Boolean` にする。中身は変えない
- [x] **Step 2:** `companion object` に `val saveQueue: ExecutorService = Executors.newSingleThreadExecutor()` を置き、`save(uri, onSaved)` は `saveQueue.execute { onSaved(saveNow(uri)) }` とする。頼んだ順に1つずつ保存することを説明に書く
- [x] **Step 3:** `SettingsActivity.saveImage` から `thread` を除き、`save(uri) { saved -> runOnUiThread { … } }` にする

### Task 2: 拒まれたときの案内を分ける

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/ActionRunner.kt`
- Modify: `app/src/main/res/values/strings.xml`

- [x] **Step 1:** `action_failed` を足す
- [x] **Step 2:** `global(id: Int)` を、`isConnected` でなければ `need_accessibility`、`perform(id)` が `false` なら `action_failed` を出す形にする

### Task 3: 通知の許可を求める時機を直す

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/ActionPicker.kt`

- [x] **Step 1:** `ActionPicker.save` の `if (action != DoubleTapAction.SLEEP)` を除く
- [x] **Step 2:** `SettingsActivity` に `registerForActivityResult(RequestPermission()) { openWallpaperPreview() }` を置き、「壁紙に設定」では、Android 13以上なら `POST_NOTIFICATIONS` を渡して `launch` し、それ以外は直接 `openWallpaperPreview()` を呼ぶ

### Task 4: 画面を開けないときと、ライトのエラーで落ちないようにする

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/TryStartActivity.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/SettingsActivity.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/ActionPicker.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/AssistActivity.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/Flashlight.kt`

**Interfaces:**
- Produces: `fun Activity.startActivityOrNotify(intent: Intent)`。`tryStartActivity` が `false` なら `cannot_open` をトーストで出す。画面が前面にあるときだけ使う

- [x] **Step 1:** `TryStartActivity.kt` に `startActivityOrNotify` を足す。`tryStartActivity` は、2種類の例外を `Log.w(LOG_TAG, "cannot start activity", e)` で記録してから `false` を返す
- [x] **Step 2:** ユーザー補助の設定、「システム設定の変更」、Geminiアプリを開く `startActivity` を `startActivityOrNotify` に替える
- [x] **Step 3:** `openWallpaperPreview` は、`tryStartActivity(direct)` が `false` のときに、一覧を `startActivityOrNotify` で開く
- [x] **Step 4:** `pickImage.launch` の `ActivityNotFoundException` と `SecurityException` を捕まえ、`Log.w(LOG_TAG, "cannot open image picker", e)` で記録してから、`cannot_open` をトーストで出す
- [x] **Step 5:** `Flashlight` の2か所で `IllegalArgumentException` も捕まえ、2種類とも `Log.w(LOG_TAG, …, e)` で記録してから、これまでの失敗と同じ扱いにする

### Task 5: 検証と文書

**Files:**
- Modify: `README.md`（「通知」の許可を求める時機）
- Modify: `docs/superpowers/specs/2026-12-24-double-tap-sleep-design.md`（通知の許可、異常時の動作の表）
- Modify: `docs/verification/pixel.md`

- [x] **Step 1:** `./gradlew testDebugUnitTest assembleDebug lintDebug` を実行する。期待: 成功、テスト21件、lintの警告5件
- [x] **Step 2:** `rg "startActivity\(|\.launch\(" app/src/main` で、失敗を扱わない呼び出しが残っていないことを確かめる
- [x] **Step 3:** 設計書の「検証」の3の4条件と、Review Focusで「コードの照合」とした3項目について、1つずつ該当するコードを読み、期待どおりかを確かめる。結果はStep 8で記録する
- [x] **Step 4:** Pixelの今の状態を記録する（有効なユーザー補助の一覧、`dumpsys package` の `POST_NOTIFICATIONS` の `granted` と `flags`、選んだ動作、`wallpaper.jpg` の写しとハッシュ、`dumpsys wallpaper` の設定中の壁紙）。許可済みの許可を取り消すとOSがアプリを終了させ、短い間に続くと壁紙が外れるおそれがあるため、取り消した後は15秒以上空け、壁紙が外れていないことを確かめてから進む。許可が無いときは取り消さず、記録だけを消す
- [x] **Step 5:** 直す前の版のまま、本アプリのユーザー補助だけを一覧から除き、通知の許可を取り消して、ホームをダブルタップする。期待: 案内が出ず、ログに `Suppressing toast` が出る
- [x] **Step 6:** 直した版を上書きで入れ、設計書の「検証」の2の残りを確かめる。許可の画面を確かめる項目の前には毎回、`pm revoke` と `pm clear-permission-flags … user-set user-fixed` で、許可を未回答に戻す。「壁紙に設定」を素早く2回押す操作も試す。期待: 落ちず、答えた後にプレビューが開いている
- [x] **Step 7:** Step 4の状態に、許可の `flags` も含めて戻し、一致を確かめる
- [x] **Step 8:** 文書を更新し、確かめた範囲と未確認の条件を書く
