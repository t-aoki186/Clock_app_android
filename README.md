# 空時計

Android 5.0（API 21）以上のスマートフォン・タブレット向けの時計です。時計は端末時刻で動き、設定した地域の天気と昼夜に合わせて背景が変わります。日本語を標準とし、画面の文言と日付書式は Android リソースで管理します。

データの取り扱いとライセンスは、設定の「アプリ情報」からも確認できます。[プライバシーポリシー](docs/PRIVACY_POLICY.md)・[MITライセンスと第三者の権利表示](LICENSE)

## アプリの更新通知

アプリを起動したときや前面に戻したときに、[GitHub Releases API](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) から最新の正式版を確認します。公開タグ（例 `v1.4.0`）と端末の `versionName` を数値で比較し、公開版が新しい場合だけ時計画面に案内を表示します。下書きとプレリリースは対象外です。

「最新のGitHub Releasesのページを開く」で[配布ページ](https://github.com/t-aoki186/Clock_app_android/releases/latest)を開きます。APKの自動ダウンロードや自動インストールは行いません。「閉じる」で案内を閉じます。「以降表示しない」を選ぶと、そのバージョンの通知だけを停止します。

確認結果は6時間再利用します。通信に失敗した場合は通知せず、15分以上経過した後の起動時や復帰時に再確認します。時計や天気の動作は継続します。

## 技術スタック

- ネイティブ Android、Java 11、Android Views と Canvas。設定画面のUIには Material Components for Android 1.13.0 とその AndroidX 依存関係を使用します。
- `minSdk 21`、`targetSdk 35`、`compileSdk 37`。Gradle 9.3.1、Android Gradle Plugin 9.1.1。現行 Flutter は API 24 以上をサポートし、現行 Compose も API 21 を対象外としているため、API 21 で動くネイティブ構成を選びました。[Flutter の対応表](https://docs.flutter.dev/reference/supported-platforms)・[Compose の最低 API 変更](https://developer.android.com/blog/posts/now-in-android-121)・[AGP 9.1.1 の互換性](https://developer.android.com/build/releases/agp-9-1-0-release-notes)
- 設定画面は横画面の2ペイン構成です。左にカテゴリ、右に操作項目を配置します。各ペインは独立してスクロールでき、狭いウィンドウではナビゲーションをアイコン表示に切り替えます。Material 1.13 の公式スライダー、スイッチ、ボタン、テキストフィールド、ダイアログなどと、テーマの配色を参照するグループ化リストを使用します。Expressive テーマを提供する 1.14 は API 23 以上が必要なため、API 21 対応の 1.13 を採用しました。[Material のリリースノート](https://github.com/material-components/material-components-android/releases)
- アプリ内のアイコンには Google の Material Icons Round と Material Symbols Rounded（preview、sell、privacy_tip、gavel）を採用し、API 21 で使える VectorDrawable として同梱しています。アイコンのライセンスは Apache License 2.0 です。[Material Icons ガイド](https://developers.google.com/fonts/docs/material_icons)・[配布元](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7)
- `SharedPreferences` に設定と天気キャッシュを保存します。画像はアプリ専用の `files/backgrounds/` に保存します。時計の IANA タイムゾーンおよび夏時間の規則には Android のタイムゾーンデータを使用します。

## ディレクトリ構成

```text
app/
  build.gradle
  src/main/
    AndroidManifest.xml
    java/jp/atserver186/clockweather/
      MainActivity.java、Dashboard*.java       画面構成・ライフサイクル
      ClockDreamService.java、ScreenSaver*.java  スクリーンセーバー・ライブプレビュー・設定
      GitHubReleases.java、Release*.java      正式版の取得・バージョン比較・更新通知
      ClockPanel.java、ClockFormats.java、ClockFont.java、FittedClockText.java  時計表示・書式・フォント
      FontEditor.java、SettingsPanes.java、SettingsCategory.java  フォント編集・設定ナビゲーション
      WeatherPanel.java、WeatherSnapshot.java  天気表示・昼夜判定
      WeatherRepository.java、WeatherCache.java  更新制御・地域別キャッシュ
      WeatherClient.java、WeatherHttp.java、WeatherTls.java、WeatherGeocoding.java  予報・通信・地域検索
      Background*.java                       背景・描画・画像保存
      Settings*.java、LocationRegionHelper.java  設定・永続化・位置情報
    res/font/、assets/licenses/                同梱フォント・ライセンス表記
    res/                                      日本語の文言・テーマ・アイコン・証明書
  src/androidTest/                            計装テスト・起動確認
gradle/wrapper/                               Gradle の固定バージョン
tests/                                        JDK だけで実行する時計テスト
```

## 開発環境とビルド

1. Android SDK Platform 37.0 に対応する Android Studio をインストールします。SDK Manager で Android SDK Platform 37.0、Android SDK Build-Tools 36.0.0、Android SDK Platform-Tools を導入します。
2. JDK 17 以上を Gradle の JDK として選び、Android Studio でこのディレクトリを開きます。ターミナルから使う場合は `JAVA_HOME` を設定し、SDK の場所を `ANDROID_HOME` またはプロジェクト直下の `local.properties` で指定します。初回の Gradle とプラグインの取得にはネットワーク接続が必要です。

   Windows で `local.properties` を使う場合は、`gradlew.bat` と同じディレクトリでファイルを作成するか、既存の `sdk.dir` 行を更新します。SDK Manager の **Android SDK Location** に表示されたパスを `/` 区切りで記入し、ドライブ名の `:` は `\:` と書きます。このファイルは端末ごとの設定で、Git の管理対象外です。

   ```properties
   sdk.dir=C\:/Users/your-name/AppData/Local/Android/Sdk
   ```

3. Windows では PowerShell から次を実行します。macOS・Linux では `./gradlew` を使います。

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

配布向け APK は `:app:assembleRelease` で生成でき、既定では `app/build/outputs/apk/release/app-release-unsigned.apk` になります。端末への配布時は Android Studio の **Generate Signed Bundle / APK** または `apksigner` で自分の鍵を使って署名してください。[Android アプリへの署名](https://developer.android.com/studio/publish/app-signing)

## 時計の書体と画面方向

時計画面を長押しすると、すりガラス状のパネルに「天気を更新」「設定」「デモ」が表示されます。「デモ」では連結ボタンで「日中」か「夜間」を選び、続いて天気を選択し、右下の「適応」を押すと時計画面に反映されます。戻る操作で選択を取り消せます。もう一度「デモ」を開き「実際の天気に戻る」を押すと通常表示に戻ります。パネルは余白をタップするか戻る操作で閉じられます。

「設定 → 外観設定 → フォント設定 → 太字フォントを利用する」をオンにすると、時刻・秒・日付の数字が Nunito Black に切り替わります。初期値はオフです。公式 TTF の Weight を 900 に固定した静的書体と SIL Open Font License を同梱しているため、Android 5.0 からオフラインで使えます。オフに戻すと以前の Google Sans Flex 設定が反映されます。未収録の日本語文字には端末のフォールバック書体を使用します。[Nunito 配布元](https://github.com/google/fonts/tree/main/ofl/nunito)

「設定 → 外観設定 → フォント設定」で「時刻」と「日付・曜日」を切り替え、太さ・傾き・文字幅を個別に設定できます。上部のプレビューはスクロール中も表示されます。「この書体を初期値に戻す」は選択中の対象だけをリセットします。

| フォント軸 | 範囲 | 初期値 |
| --- | --- | --- |
| 太さ（wght） | 1〜1000 | 400 |
| 傾き（slnt） | −10〜0 | 0 |
| 文字幅（wdth） | 25〜151 | 100 |

- Google Fonts 公式配布の Google Sans Flex を同梱しています。元の TTF の SHA-256 は `a9ac770798857d5e8ac593ced42b22e40a7c08cec98319f92b0eccc2783a77ba` です。上記はファイルの `fvar` の値です。残りの軸は `opsz=18`、`ROND=0` を使用します。日本語の漢字や仮名など未収録の文字は Android のフォールバック書体で表示します。これらの字形は Google Sans Flex の調整対象外です。[Google Fonts](https://fonts.google.com/specimen/Google+Sans+Flex)・[書体とライセンス](https://github.com/googlefonts/googlesans-flex)
- Android 8.0（API 26）以降では TextView の可変軸 API を使用します。API 21〜25 は全軸を初期値で固定した静的 TTF を読み込み、調整スライダーを無効にします。再生成には fontTools の `fonttools varLib.instancer google_sans_flex.ttf wght=400 slnt=0 wdth=100 opsz=18 ROND=0 -o google_sans_regular.ttf` を使用できます。通常の APK ビルドに Python は不要です。[Android の可変軸 API](https://developer.android.com/reference/android/widget/TextView#setFontVariationSettings(java.lang.String))
- メイン画面は `sensorLandscape` で左右の横向きを要求します。スクリーンセーバーの編集画面は縦横両対応です。大画面端末やマルチウィンドウでは OS が向きやウィンドウ寸法を決めることがあります。[Android の画面方向](https://developer.android.com/guide/topics/manifest/activity-element#screen)

## 時計と天気の表示比率

時計の領域を 30〜70％の範囲で 5％ずつ変更できます。天気には残りの領域が割り当てられます。初期値は時計 55％、天気 45％です。各画面の設定は個別に保存され、右上のリセットボタンはその画面だけを初期値に戻します。

| 対象 | 設定場所 | プレビューと反映先 |
| --- | --- | --- |
| アプリ | 設定 → 外観設定 | 時計画面の左右の配分。狭い画面などで上下に並ぶ場合は高さの配分 |
| ウィジェット | 設定 → ウィジェット | 「時計と天気」の表示例。配置済みのすべての「時計と天気」に反映し、単体・シェイプは変更しません |
| スクリーンセーバー | 設定 → ディスプレイ → スクリーンセーバー | 横向きでは左右、縦向きでは上下の配分。ライブプレビュー・全画面表示・実際のスクリーンセーバーで共通 |

スライダーを動かすとプレビューが変わります。比率は余白を除いた領域に対する値です。アプリとウィジェットのプレビューは取得済みの天気を使い、未取得の場合は晴れのサンプルを表示します。ウィジェットの実際の文字サイズは配置先の寸法に合わせて変わります。

## スクリーンセーバー

1. 時計画面を長押しし、「設定 → ディスプレイ → スクリーンセーバー」を開きます。
2. 「横向き」「縦向き」と表示スタイルを選びます。設定は自動で保存されます。初期設定は横向き・ライブ天候です。
3. 「全画面で確認」またはプレビューをタップして拡大します。再度タップするか、戻る操作で編集に戻ります。天気のチップで試した晴れ・雨・雪・夜などはプレビューだけに反映されます。「現在の天気」で通常表示に戻ります。
4. 「OS設定で有効化」から Android のスクリーンセーバー一覧で「空時計」を選び、充電時などの開始条件を指定します。端末の設定から「空時計」のカスタマイズを開くこともできます。端末によってはこの設定が提供されていません。

「ライブ天候」はメイン画面の背景設定（画像・明るさ・天気による切り替え・アニメーション）を使います。「ピュアブラック」は背景を黒一色にして、背景アニメーションを停止します。両方とも時計の書体・タイムゾーン・秒・日付、天気の地域・単位・更新間隔、焼き付き防止の設定を引き継ぎます。

Android 標準の [DreamService](https://developer.android.com/reference/android/service/dreams/DreamService) で表示します。画面に触れると終了します。起動タイミングは OS が決めます。アプリの「画面を常に点灯」が有効で時計画面を表示中の場合など、端末が待機状態にならない間は自動で始まりません。

## 天気 API とデータの扱い

ホーム画面を長押しし、ウィジェット一覧の「空時計」から「時計と天気」「時計」「天気」「天気シェイプ」を追加できます。先頭の3種類は背景透過です。天気シェイプは昼夜で配色を切り替えます。「設定 → ウィジェット → タップで開くアプリ」で、4種類共通の起動先を選べます。初期値は「空時計（標準）」です。選んだアプリが削除された場合は空時計を開きます。

標準フォントの時計はホームアプリの TextClock で動作し、タイムゾーン・12/24時間制・秒・日付の設定を使用します。文字の大きさは配置幅に合わせます。Android 15以降では時計と日付の可変フォント軸を反映します。Android 8〜14では既定の軸を使用し、Android 7以前では標準書体・極太書体にフォールバックします。

「時計」と「時計と天気」で秒を表示すると、標準フォントでも Nunito Black でも、分の右下に白い数字で秒が表示されます。秒の文字サイズはアプリ画面と同じく時・分の34%です。12時間表記では「午前」「午後」を秒の上に表示します。

「設定 → 外観設定」でアニメーションとハプティクスを個別に変更できます。初期値はAndroid 5〜9でオフ、Android 10以降でオンです。背景アニメーションは全体と背景の両方の設定がオンのときに動きます。振動は端末側のタッチフィードバック設定に従います。

「設定 → ウィジェット」で、時計には Nunito Black（太さ900）、天気には Nunito ExtraBold（太さ800）を個別に選べます。時計の設定は「時計」と「時計と天気」の時刻・日付に反映されます。初期値は両方オフで、更新時は以前の共通設定を引き継ぎます。太字の時計はアプリ側で描画してホームに渡すため、Xperiaホームでも同じ書体を使用します。画面点灯中は秒表示を更新します。Android 12以降では「設定 → ウィジェット → 時計の正確な更新を許可」で毎分の更新を許可できます。未許可でアプリのプロセスが終了すると、OSが次の更新を配信するまで太字時計が遅れることがあります。天気は設定された間隔で次の取得を予約し、ネットワークの復帰後に再開します。アプリの現在・体感・最高・最低気温は時刻用のフォントに連動し、ウィジェットの気温はウィジェット専用設定がオンのときにNunito 800を優先します。日本語などの未収録文字には端末の代替書体を使用します。[同梱した静的フォントの配布元](https://github.com/google/fonts/blob/c7e2740188205a85323c7385547f6f59b4f2245a/ofl/nunito/Nunito-ExtraBold.ttf)

天気ウィジェットはアプリ内の実際の予報キャッシュを共有します。配置時に次回取得を予約し、以後はキャッシュの取得時刻と設定間隔から次回の予約を作ります。失敗後は同じ地域への再試行を最低5分空け、サーバー指定の待ち時間も尊重します。省電力制御により更新時刻は前後します。時計単体の配置で天気通信は発生しません。

横画面の時計の右側に天気アイコンと現在気温を大きく表示し、その下に体感温度・最高・最低・降水確率を表示します。体感温度は Open-Meteo の現在値 `apparent_temperature` を使い、取得値がない古いキャッシュでは「—」を表示します。予報を取得している間、右上の更新ボタンには公式 Material Components の `LoadingIndicator` と `Widget.Material3.LoadingIndicator.Contained` によるシェイプモーフィングを表示します。

- Forecast API は `api.open-meteo.com/v1/forecast` へ HTTPS GET を送信します。現在の気温と WMO 天気コード、時間ごとの降水確率、日ごとの最高・最低気温と日の出・日の入りを取得します。降水確率は取得した現在値を含む時間帯の値です。気温は摂氏で保存し、華氏を選ぶと表示時に変換します。更新時刻は取得に成功した時点を対象地域の現地時刻で表示します。[Forecast API](https://open-meteo.com/en/docs)
- Geocoding API は `geocoding-api.open-meteo.com/v1/search` に設定画面で入力された地域名を送信します。位置情報で設定する場合はユーザーが操作したときに位置を取得し、小数第2位に丸めた緯度経度で天気を取得します。手動での地域検索は位置情報の許可なしで使えます。[Geocoding API](https://open-meteo.com/en/docs/geocoding-api)・[GeoNames](https://www.geonames.org/)
- 既定は東京、30分間隔です。15・30・60・120・180分から選択できます。取得処理は一度に1回で、同じ地域の手動再取得は前回の試行から最低1分空けます。429 応答ではサーバー指定の待ち時間を考慮します。時計画面はアプリが前面にいる間に自動更新します。天気ウィジェットは上記の間隔でバックグラウンドでも更新します。失敗時は同じ地域の最後の成功データを表示します。
- キー不要の無料エンドポイントは非商用利用向けです。公開時に広告・サブスクリプションなどの商用利用をする場合は、商用プランの契約または自前の配信元が必要です。無料利用の上限は1分あたり600、1時間あたり5,000、1日あたり10,000、月あたり300,000リクエストです。天気データは CC BY 4.0 で、アプリに出典を表示しています。[利用規約](https://open-meteo.com/en/terms)・[利用プラン](https://open-meteo.com/en/pricing)・[データライセンス](https://open-meteo.com/en/license)
- API 21〜25 では、Open-Meteo の予報・地域検索の2ホストに限り TLS 1.2 を有効にし、OS の信頼ストアまたは同梱した ISRG Root X1・X2 で証明書チェーンを検証します。ホスト名の検証も行います。API 26 以上では OS 標準の HTTPS 設定を使用します。[ISRG の証明書](https://letsencrypt.org/certificates/)・[Android の TLS 対応](https://developer.android.com/reference/javax/net/ssl/SSLSocket)
- 接続に失敗した場合、`adb logcat -d -s WeatherHttp:W` で DNS、タイムアウト、TLS、証明書の有効期間などの分類を確認できます。ログに緯度・経度や検索語は含まれません。

## 背景の変更と追加

- 「設定 → 外観設定 → 背景」から端末内の画像を選択し、プレビューできます。背景は天気・昼夜に一致する個別画像、共通画像、内蔵グラデーションの順に選ばれます。自動切り替えを無効にした場合は共通画像か固定背景を使用します。天気アニメーションの設定は画像の指定と独立しています。
- 画像は最大64 MiBの入力を受け付け、最長辺を約1,920ピクセル以下に縮小して保存します。表示は中央を基準にトリミングします。元画像を選べる形式は OS と端末の画像デコーダーが対応する形式です。
- 内蔵背景を変えるには `BackgroundPalette.java` の昼夜別カラーを編集します。天気種別を追加する場合は `WeatherKind.java` で WMO コードに対応付け、`BackgroundPalette.java` と `BackgroundEffects.java` に配色と描画を追加します。`WeatherPanel.java` のアイコンの割り当て、`weather_strings.xml` の文言、背景・天気のテストも更新します。
- 描画順はグラデーション／画像、天気エフェクト、コントラスト用オーバーレイ、時計・天気、操作 UI です。時計の更新とエフェクトの描画を分け、エフェクトは Android 6.0 以下では最大24 fps、その他では最大30 fps に抑えます。

## モックとテスト

デバッグ APK は ADB の Intent extra で天気を固定できます。以下は雪の夜と固定時刻で起動する例です。`mock_weather` は `CLEAR`, `CLOUD`, `RAIN`, `SNOW`, `FOG`, `THUNDER`, `UNKNOWN`、`mock_day` は `true` または `false` です。`mock_time` は UNIX 時刻のミリ秒で、省略時は時計が通常どおり動きます。extra を付けずに起動すると通常の天気取得に戻ります。リリース APK ではこれらの extra は無効です。

```powershell
adb shell am start -S -n jp.atserver186.clockweather/.MainActivity --es mock_weather SNOW --ez mock_day false --el mock_time 1767533645000
```

```powershell
.\gradlew.bat :app:assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w jp.atserver186.clockweather.test/jp.atserver186.clockweather.ClockInstrumentation
```

計装テストは14種類の背景、画像の優先順位・永続化・リセット、天気 JSON と地域別キャッシュ、設定、横画面指定、設定カテゴリ・書体編集の遷移、OSごとのフォント軸・極端な値での時計表示、デバッグ起動を確認します。スクリーンセーバーでは縦横と表示スタイルの組み合わせ、保存、サンプルの切り替え、全画面の開始・終了を確認します。OS との連携は端末のスクリーンセーバー設定で「空時計」を選び、プレビューまたは「今すぐ開始」で確認してください。時計の書式・夏時間・更新境界は JDK 単体でもテストできます。

接続互換性を確認する場合は、同じ計装テストを `adb shell am instrument -w -e live_weather true jp.atserver186.clockweather.test/jp.atserver186.clockweather.ClockInstrumentation` で実行します。このオプションでは Open-Meteo の予報と地域検索の実際の HTTPS 応答も確認します。

更新通知のテストでは、模擬応答でバージョン比較、通信失敗、通知の非表示、リンク先を確認します。`-e live_releases true` を付けると GitHub の公開 API でも最新の正式版を取得します。

表示の確認用に `-e capture_ui true` を付けると、デバッグアプリのキャッシュに `ui-settings.png`、`ui-appearance.png`、`ui-font.png`、`ui-clock.png`、更新通知の `ui-release-light.png` と `ui-release-dark.png` を保存します。

```powershell
New-Item -ItemType Directory -Force build/host-tests
javac --release 11 -encoding UTF-8 -d build/host-tests app/src/main/java/jp/atserver186/clockweather/ClockFormats.java tests/ClockFormatsChecks.java
java -cp build/host-tests jp.atserver186.clockweather.ClockFormatsChecks
```

## 既知の制限

- 日の出・日の入りが利用できない日は現地時刻の6時から18時を日中とします。現在地の設定時は予報が返るまで端末のタイムゾーンを使い、地域情報にタイムゾーンが含まれない場合は経度から近似します。時計設定の IANA データは端末 OS の更新状況に依存します。
- 位置情報は端末や設定によって取得に失敗する場合があります。Android 5.x の権限モデルではインストール時に権限が表示されます。アプリはユーザーが「現在地を使う」を選んだときだけ位置情報を読み取ります。
- ナビゲーションバーを隠しても、Android システムの操作で一時的に再表示されます。システム追従テーマは OS のナイトモードに従います。ナイトモードが提供されない端末でもライト・ダークを手動で選べます。
- 長時間の画面点灯は電力を消費します。焼き付き対策は時計・天気の表示位置を少しずつ動かします。
