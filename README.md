# ダブルタップスリープ

ホーム画面の空いている場所を2回タップすると、画面をスリープ(ロック)する Android アプリです。root 化は不要で、ロックした後も指紋で解除できます。

## 仕組み

1. ライブ壁紙が、ホームアプリから送られるタップ通知(`WallpaperManager.COMMAND_TAP`)を受け取ります。
2. 300ミリ秒以内の2回のタップをダブルタップと判定します。
3. ユーザー補助サービスが画面をロックします。

アイコンやウィジェットのタップ、スワイプ、長押しでは動作しません。

## 動作確認した端末

| 機種 | Android | ホームアプリ |
|---|---|---|
| Pixel | 17 | Pixel Launcher |
| Xperia | 17 | Xperiaホーム |

Android 9(API 28)以上を対象にしています。タップ通知を送らないホームアプリでは動作しません。確認の記録は [docs/verification](docs/verification) にあります。

## 権限とプライバシー

- インターネット権限はありません。
- ユーザー補助サービスは画面のロックだけを行います。画面の内容の取得も、操作イベントの受け取りもしません(`canRetrieveWindowContent="false"`)。
- ユーザー補助を有効にするとき、Android は「フルアクセス」を求める警告を表示します。この文面は OS が決めているもので、アプリからは変更できません。

## ビルドとインストール

Android SDK(API 37)と、Android Studio に付属する JDK を使います。以下は macOS の例です。

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

単体テストは `./gradlew testDebugUnitTest` で実行します。

## 設定

1. アプリを開き、必要なら「画像を選ぶ」で壁紙の画像を選びます。
2. 「壁紙に設定」を押します。今の壁紙は置き換わります。
3. 「ユーザー補助を開く」を押し、「ダブルタップスリープ」を有効にします。

有効にできないときは、アプリ情報の右上のメニューから「制限付き設定を許可」を選んでください。

使うのをやめるときは、別の壁紙を設定してからアプリをアンインストールしてください。

## ライセンス

[MIT License](LICENSE)
