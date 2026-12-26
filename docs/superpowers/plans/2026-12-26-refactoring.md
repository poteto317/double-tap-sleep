# コード全体の整理 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** アプリの振る舞いを変えずに、重複と誤りやすい状態の持ち方をなくし、壊れたことに気づけるテストを足す。

**Architecture:** 新しい層は作らない。重ね表示の失敗の扱いを `WindowManager` の拡張関数1つに、画像の展開を非公開の関数1つに集める。読み込んだ画像の状態は1つの値にまとめる。

**Tech Stack:** Kotlin、JUnit 4、Gradle 9.9.4、AGP 9.5.3

**Spec:** [設計書](../specs/2026-12-26-refactoring-design.md)

## Global Constraints

- 利用者から見える動作、端末に保存する値、OSに登録した部品のクラス名を変えない
- 不具合らしき点を見つけても直さず、報告する
- ライブラリを足さない
- コメントと文書は日本語で書き、数字と助数詞の間に空白を入れない
- コミットは実装中には行わず、フローの `commit-ja` で責務ごとに分ける

## 気をつける知見

- L-8210、L-8223: 共通化するとき、呼び出し元ごとの例外の扱いの違いを残す（Task 3、4）
- L-8293: テストが直接読むファイルを、Gradle のテストの入力に登録する（Task 2）
- L-590、L-198: 確認した内容と文書の記述を一致させる（Task 7、8）

## Review Focus

どれも単体テストでは動かせないため、差分を読むことと、Task 7の実機での確認で見る。

- 重ね表示に失敗したとき: `MessageOverlay` は `false` を返し、`view` は `null` のまま。`ScreenCover` は待たずに進む
- 画像を保存していないとき: 色の変更をOSへ伝えない
- 画像を読んでいる間に差し替わったとき: 次に表示されたときに読み直す
- 壊れた画像のとき: 単色で表示し、表示のたびに読み直さない
- 開く権限の無い画像を選んだとき: 落ちずに失敗の文を出し、以前の画像を残す

---

### Task 1: 保存する値の固定

**Files:**
- Modify: `app/src/test/java/dev/doubletapsleep/DoubleTapActionTest.kt`
- Modify: `app/src/main/java/dev/doubletapsleep/DoubleTapAction.kt`

- [x] **Step 1: テストを足す**

```kotlin
/** 値を変えると、更新前に選ばれていた動作が、何も知らされずスリープに戻る。 */
@Test
fun savedKeysNeverChange() {
    val expected = mapOf(
        DoubleTapAction.SLEEP to "sleep",
        DoubleTapAction.SCREENSHOT to "screenshot",
        DoubleTapAction.FLASHLIGHT to "flashlight",
        DoubleTapAction.LAUNCH_APP to "launch_app",
        DoubleTapAction.CAMERA to "camera",
        DoubleTapAction.ASSISTANT to "assistant",
        DoubleTapAction.VOLUME_PANEL to "volume_panel",
        DoubleTapAction.AUTO_ROTATE to "auto_rotate",
        DoubleTapAction.TETHERING to "tether_settings",
    )
    assertEquals(expected, DoubleTapAction.entries.associateWith { it.key })
}
```

- [x] **Step 2: 失敗できることを確かめる** — `TETHERING` の値を一時的に `"tethering"` にして `./gradlew testDebugUnitTest --tests '*DoubleTapActionTest'` を実行する。`savedKeysNeverChange` だけが失敗する。元に戻すと成功する
- [x] **Step 3: `TETHERING` の行の上に注記を書く** — `// 値は名前と違うが、変えると保存済みの選択が失われる。`

### Task 2: 2つのXMLの検査

**Files:**
- Rename: `app/src/test/java/dev/doubletapsleep/WallpaperSettingsTest.kt` → `SettingsActivityReferenceTest.kt`
- Modify: `app/build.gradle.kts`

- [x] **Step 1: テストを書き直す** — `wallpaperOpensSettingsActivity()` と `accessibilityServiceOpensSettingsActivity()` の2件。どちらも `assertEquals(SettingsActivity::class.java.name, settingsActivityIn("wallpaper.xml"))`（後者は `"accessibility_service.xml"`）。`private fun settingsActivityIn(fileName: String): String` は、`src/main/res/xml/` のXMLの最上位の要素から `android:settingsActivity` を返す
- [x] **Step 2: 入力を登録する** — `inputs.files("src/main/res/xml/wallpaper.xml", "src/main/res/xml/accessibility_service.xml").withPathSensitivity(PathSensitivity.RELATIVE)`。上のコメントのテスト名を `SettingsActivityReferenceTest` に、「このファイル」を「これらのファイル」に直す
- [x] **Step 3: 失敗できることを確かめる** — テストが一度成功した後、XMLの値の末尾に `X` を足して `./gradlew testDebugUnitTest` を実行する。1ファイルずつ行い、対応する1件だけが失敗する。元に戻すと成功する

### Task 3: 重ね表示の失敗の扱いを1か所にする

**Files:**
- Create: `app/src/main/java/dev/doubletapsleep/TryAddView.kt`、`app/src/main/java/dev/doubletapsleep/LogTag.kt`
- Modify: `MessageOverlay.kt`、`ScreenCover.kt`、`ActionRunner.kt`（同じフォルダ）

**Interfaces:**
- Produces: `fun WindowManager.tryAddView(view: View, params: WindowManager.LayoutParams): Boolean`、`const val LOG_TAG = "DoubleTapSleep"`

- [x] **Step 1: 2つのファイルを作る** — `tryAddView` は `addView` を呼んで `true` を返す。`WindowManager.BadTokenException` だけを捕まえ、`Log.w(LOG_TAG, "cannot add overlay", e)` の後に `false` を返す。`MessageOverlay` にある、落とせない理由のコメントをここへ移す
- [x] **Step 2: 呼び出し元を替える** — `MessageOverlay.show` は `if (!windows.tryAddView(text, params)) return false`、`ScreenCover.cover` は `if (!windows.tryAddView(cover, params)) return proceed()`。3つのクラスの `TAG` を消し、`ActionRunner` のログは `LOG_TAG` を使う

### Task 4: 画像の展開を1か所にする

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/WallpaperImageStore.kt`

- [x] **Step 1: 非公開の `decode` を作り替える** — `private fun decode(source: ImageDecoder.Source, targetSize: (width: Int, height: Int) -> Pair<Int, Int>): Bitmap`。`ALLOCATOR_SOFTWARE` と `setTargetSize` はこの中だけに置く
- [x] **Step 2: 呼び出し元を替える** — `load` は `decodeSize(width, height, screenWidth, screenHeight)`、`save` は `fitWithin(width, height, MAX_SIDE_PX)` を渡す。`createSource` と `decode` の呼び出しは、今の `try` の中に置く。捕まえる例外は、`load` が `IOException`、`save` が `IOException` と `SecurityException` のまま

### Task 5: ファイル名の変更

- [x] **Step 1:** `git mv` で `StartActivity.kt` を `TryStartActivity.kt` に改名する。中身は変えない

### Task 6: 読み込んだ画像の状態を1つの値にする

**Files:**
- Modify: `app/src/main/java/dev/doubletapsleep/TapWallpaperService.kt`

- [x] **Step 1: 値の型を作る** — 同じファイルに `private data class ImageKey(val modified: Long, val width: Int, val height: Int)`。どの時点の画像を、どの大きさの画面に合わせて読んだかを表す、と書く。`imageModified` と `imageScreen` を `private var loadedKey = ImageKey(modified = 0L, width = 0, height = 0)` に替える
- [x] **Step 2: 比較と更新を替える**

```kotlin
/** これから読む画像の状態。画面の大きさが決まっていない、または読み込み済みなら null。 */
private fun keyToLoad(holder: SurfaceHolder): ImageKey? {
    val screen = holder.surfaceFrame
    if (screen.isEmpty) return null
    return ImageKey(store.lastModified(), screen.width(), screen.height())
        .takeIf { it != loadedKey }
}

private fun reloadIfNeeded(holder: SurfaceHolder): Boolean {
    val key = keyToLoad(holder) ?: return false
    val replaced = key.modified != loadedKey.modified
    image = store.load(key.width, key.height)
    loadedKey = key
    return replaced
}
```

`onVisibilityChanged` は `if (visible && keyToLoad(surfaceHolder) != null) onSurfaceRedrawNeeded(surfaceHolder)`。`reloadIfNeeded` の今の説明は残す。使わなくなった `Rect` の import を消す

### Task 7: 検証と、繰り返しの調査

- [x] **Step 1:** `./gradlew testDebugUnitTest assembleDebug lintDebug --parallel` が成功する。テストは21件（19件に、Task 1と2で1件ずつ足す）に、繰り返しで足した件数を加えた数、失敗0件。lint の警告は5件のまま
- [x] **Step 2:** 新しいサブエージェントに、設計書の「直す基準」と「直さないと判断した箇所」を渡し、コード全体を調べさせる。基準に合う箇所があれば直し、設計書の「直す箇所」に足す。単体テストと実機のどちらで確かめるかを決めて「検証」にも足し、Step 1からやり直す。0件なら終える
- [x] **Step 3:** 変更の前後を、設計書の「守ること」と1つずつ照らす。`git diff origin/main -- app/src/main` に出ない未追跡のファイル（`TryAddView.kt`、`LogTag.kt`）は、`git status --short` で洗い出して全文を読む。実機で起こしにくい5つの条件（重ね表示の失敗、開く権限の無い画像、読んでいる間の差し替わり、未保存のときの色の通知、壊れた画像）は、ここで確かめる
- [x] **Step 4:** 利用者の許可を得てから、2台の実機に上書きで入れ、次の表を確かめる。入れるビルドを作った直後に、`find app/src/main -type f | sort | xargs sha256sum` の結果をリポジトリの外に保存する。始める前に、選ばれている動作、自動回転、テザリングの状態を記録し、`run-as dev.doubletapsleep` で `files/wallpaper.jpg` の写しをアプリ専用領域の中に作る。終わったら、すべて元に戻して写しを消す。この後に `app/src/main` のファイルが変わったら、関わる項目をやり直す

結果: Pixelは5項目を確認した。Xperiaは使用中だったため、利用者の判断で5項目を省き、上書きで入れられること、ユーザー補助の接続、クラッシュの記録が無いことだけを確かめた。

| 項目 | 操作 | 期待する結果 |
|---|---|---|
| 画像の表示 | 入れた後にホームを表示する | 入れる前と同じ画像が、同じ位置に出る |
| 短い文の表示 | 動作を自動回転にして、ホームをダブルタップする | 画面下に「自動回転: オン」または「自動回転: オフ」が出て、約2秒で消える |
| 設定画面を隠す | 動作をテザリングにして、ホームをダブルタップする。もう一度行って元の状態に戻す | 切り替わる間、直前のホームの写しが見え、設定画面は見えない。終わると結果の文が出る |
| 画像の選び直し | 設定画面で別の画像を選び、ホームへ戻る | 選んだ画像に替わる |
| 画面の大きさの変化 | `adb shell wm size` で縦横比の違う大きさにし、ホームを見た後 `wm size reset` で戻す | どちらでも、画像が画面いっぱいに、縦横比を保って出る |

### Task 8: 文書

- [x] **Step 1:** `docs/superpowers/specs/2026-12-24-double-tap-sleep-design.md` の検証の節にある「`wallpaper.xml` に登録した設定画面のクラス名のテスト」を、`wallpaper.xml` と `accessibility_service.xml` の両方にする。同じ文書の構成の表は、部品の役割と依存先が変わらないので直さない。過去の設計書とプランは当時の記録なので直さない
- [x] **Step 2:** `docs/verification/pixel.md` と `xperia.md` の末尾に、実機で確かめた項目と結果を足す。確かめられなかった項目と、差分だけで確かめた条件は未確認と書く。確認したコードは、着手前のコミット `dd880e1` に設計書の変更を加えたデバッグビルドと書く。コミットした後に同じコマンドの結果と比べ、確認した時点から `app/src/main` が変わっていないことを確かめる
