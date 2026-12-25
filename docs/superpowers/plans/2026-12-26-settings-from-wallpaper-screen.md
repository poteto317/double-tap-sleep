# 壁紙の画面から設定を開く 実装プラン

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** ホーム画面の長押しから進む壁紙の画面で、このアプリの設定画面を開けるようにする。

**Architecture:** ライブ壁紙のメタデータ（`wallpaper.xml`）に設定画面のクラス名を登録する。入口のボタンは OS の壁紙アプリが表示する。登録した文字列がクラス名と一致することを単体テストで守る。

**Tech Stack:** Kotlin、Android のリソース XML、JUnit 4

**Spec:** `docs/superpowers/specs/2026-12-26-settings-from-wallpaper-screen-design.md`

## Global Constraints

- `SettingsActivity.kt` と `AndroidManifest.xml` は変更しない。
- 依存ライブラリを足さない。
- コミットは開発フローの後の手順でまとめて行う。タスクの中ではコミットしない。

## Review Focus

- クラスの名前やパッケージを変えて XML の文字列だけが古いまま残る: テストが失敗して気づける（Task 1 のテスト）。

ほかに、このアプリのコードが扱う入力は無い。

---

### Task 1: 設定画面の登録と、クラス名との一致のテスト

**Files:**
- Create: `app/src/test/java/dev/doubletapsleep/WallpaperSettingsTest.kt`
- Modify: `app/src/main/res/xml/wallpaper.xml`
- Modify: `app/build.gradle.kts`

- [x] **Step 1: テストを書く**

作業ツリーには試作の1行が既に入っているので、先に `wallpaper.xml` から `android:settingsActivity` の行を外しておく。単体テストの作業ディレクトリは `app/`。

```kotlin
package dev.doubletapsleep

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperSettingsTest {

    /** 値は文字列なので、クラスの名前を変えて食い違ってもビルドは通ってしまう。 */
    @Test
    fun settingsActivityMatchesClassName() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val wallpaper = factory.newDocumentBuilder()
            .parse(File("src/main/res/xml/wallpaper.xml")).documentElement

        assertEquals(
            SettingsActivity::class.java.name,
            wallpaper.getAttributeNS("http://schemas.android.com/apk/res/android", "settingsActivity"),
        )
    }
}
```

- [x] **Step 2: 失敗を確かめる**

Run: `./gradlew testDebugUnitTest --tests "dev.doubletapsleep.WallpaperSettingsTest"`
Expected: FAIL（期待 `dev.doubletapsleep.SettingsActivity`、実際は空文字列）

- [x] **Step 3: `wallpaper.xml` の `<wallpaper>` に次の属性を足す**

```xml
    android:settingsActivity="dev.doubletapsleep.SettingsActivity"
```

- [x] **Step 4: `wallpaper.xml` だけを変えてもテストが走るようにする**

`app/build.gradle.kts` に次を足す。値だけを書き間違えて `./gradlew testDebugUnitTest` を実行し、省かれずに失敗することを確かめてから元に戻す。

```kotlin
// WallpaperSettingsTest が直接読む。入力に登録しないと、このファイルだけを変えたときにテストが省かれる。
tasks.withType<Test>().configureEach {
    inputs.file("src/main/res/xml/wallpaper.xml").withPathSensitivity(PathSensitivity.RELATIVE)
}
```

- [x] **Step 5: 全体の検証**

Run: `./gradlew testDebugUnitTest assembleDebug lintDebug`
Expected: BUILD SUCCESSFUL

- [x] **Step 6: 実機で確認した試作の版と同じであることを確かめる**

Run: `git diff ab15430 -- app/src/main`
Expected: 差分は `wallpaper.xml` の `settingsActivity` の1行だけ

`wallpaper.xml`・`AndroidManifest.xml`・`SettingsActivity.kt`・`TapWallpaperService.kt` にほかの差分があれば、実機2台での確認をやり直す。後のリファクタリングやレビューの修正で変わったときも同じ。

### Task 2: 文書の更新

**Files:**
- Modify: `README.md`（「設定」の節）
- Modify: `docs/verification/pixel.md`、`docs/verification/xperia.md`
- Modify: `docs/superpowers/specs/2026-12-24-double-tap-sleep-design.md`

- [x] **Step 1: README の「設定」の節の、「有効にできないときは、」の段落の直後に次の段落を足す**

> 設定した後は、ホーム画面からもこの設定画面を開けます。空いている場所を長押しし、「壁紙とスタイル」→「ホーム画面」のプレビュー →「編集」(鉛筆のアイコン)の順に押してください。ボタンの名前や位置は、機種や OS の版で変わることがあります。

- [x] **Step 2: 実機の記録を2つの文書の末尾に追記する**

冒頭の箇条書きの直前に「次の確認日と確認したコードは、最初の受け入れ確認のもの。後から足した確認は、末尾の節に書く。」を足す。

末尾の節の見出しは `## 壁紙の画面から設定を開く（2026-12-26）`。端末（Pixel 10 Pro XL / XQ-GE44、Android 17）、`adb` で画面を操作して確かめたこと、確認したコード（`ab15430` に `settingsActivity` の1行を足したデバッグビルド）を書き、次の結果を表にする。

| 操作 | 期待する結果 | 結果 |
|---|---|---|
| 長押し →「壁紙とスタイル」→「ホーム画面」のプレビュー →「編集」 | 設定画面が開く | 合格 |
| 設定画面で戻る操作 | 壁紙のプレビューに戻る | 合格 |
| 設定画面の「壁紙に設定」で開くプレビューの「設定…」（歯車） | 設定画面が開く。戻る操作でプレビュー、設定画面、ホーム画面の順に戻る | 合格 |
| その後ホームへ戻る | 設定済みの壁紙が変わらない | 合格 |

Xperia では、最初の1回だけ、プレビューを押した後にホーム画面へ戻っていた。やり直した2回では、どちらもプレビューが開いた。最初の1回の原因は分かっていない。このことも `xperia.md` に書く。

- [x] **Step 3: 元の設計書を更新する**

構成の表の `SettingsActivity` の役割の末尾に「。壁紙の画面からも開ける（[設計書](2026-12-26-settings-from-wallpaper-screen-design.md)）」を足す。「検証」の 1 を「`DoubleTapDetector`、`DoubleTapAction`、`centerCrop`、`decodeSize`、`fitWithin` の単体テストと、`wallpaper.xml` に登録した設定画面のクラス名のテスト」にする。

- [x] **Step 4: `grep -rn "設定画面" README.md docs/superpowers/specs` で、設定画面の開き方の説明が新しい経路と矛盾しないことを確かめる**
