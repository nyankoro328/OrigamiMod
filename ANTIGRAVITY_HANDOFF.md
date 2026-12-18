# OrigamiMod 開発引き継ぎ

対象は main の 670a19e 時点。最初に [AGENTS.md](AGENTS.md) と直近の差分を確認してください。AGENTS.md には過去の検証記録もあるため、バージョンや操作が異なる場合は現行コードを優先します。

## 最初に確認すること

Windows の IntelliJ IDEA と PowerShell で開発しています。日本語でやり取りし、開発者がゲーム内で試せる単位に分けて進めてください。次の実装テーマは未決定です。

```powershell
git status -sb
git log -3 --oneline
git diff
git diff --cached
java -version
.\gradlew.bat --version
.\gradlew.bat build
```

- Minecraft Java 26.2、NeoForge 26.2.0.88、JDK 25、Gradle Wrapper 9.2.1。現在の通信バージョンは **24**。クライアントとサーバーを揃えます。26.4 の試行は別作業なので混ぜないでください。
- Codex と同時に作業する場合は別ブランチと別 worktree を使い、担当ファイルを先に分けてください。既存差分、`run/saves/`、`run/origami/`、退避先の `.trash/` を保護し、ログはコミットに含めません。
- 起動は `.\gradlew.bat runClient`。任意連携は `.\gradlew.bat runClient -PwithTrinkets`。同じ作業ディレクトリでの二重起動と Trinkets の二重導入を避けます。
- 配布物は `build/libs/origamimod-1.0.0.jar`。Oriedita の計算ライブラリは build.gradle の prepareOrigamiCore と JarJar で同梱します。元の libs 内の JAR は変更しません。

## 作品の制作から展示まで

展開図（CP）、折り畳み図、完成写真を一つの折り紙作品として管理します。写真は作品に紐付けます。既存の Oriedita の計算処理と描画処理を活用してください。

Java の起点は `src/main/java/com/nyankoro/origamimod/`。クラス名で検索すると各処理を追えます。

| 操作 | 主な入口と注意点 |
| --- | --- |
| 作業台を開く | `/give @s origamimod:origami_workbench` で入手し、設置して右クリック。コマンドは `/origami_editor`。画面を開いても世界は進行します。 |
| 展開図を編集する | OrigamiEditorScreen から新規作図、外部 .cp のドロップ、保存済み CP、同梱作品を利用。DrawingDocument が線と交点を管理します。頂点の矛盾がゼロでも全体の折り畳みが成立するとは限りません。 |
| 試し折りする | FoldCompareScreen で表裏を比較し、独立したグループ単位で重なり順を変更。OrigamiSettingsScreen で角度・配色・用途を調整し、保存のみ、または保存とアイテム化を選択します。 |
| 設置・装備する | 展開図と折り畳み図は壁・床・天井に設置可能。設置前は半透明プレビュー、設置後は右クリックで調整。設置時の向きが基準の 0°。装備調整は `/origami_fit`。腕は Trinkets Updated 導入時に利用できます。 |
| 投影する | `/give @s origamimod:origami_projector` で投影台を入手。展開図・折り畳み図・完成写真を切り替え、サイズや高さ、走査線、投影光を調整できます。各クライアントで水平位置に合わせて表示面を垂直に保ちます。 |

## 保存と通信

- ローカル CP は開発時の `run/origami/` に保存します。WorkArchive は `finished/*.origami` を ZIP として扱い、work.json、pattern.cp、settings.json、表裏の PNG、サムネイル、写真をまとめます。名前変更時は作品 ID を維持します。
- WorkPhoto は PNG・JPEG を最大8枚、入力は各20 MiBまで扱います。保存時の長辺上限は1024px、投影・直接設置用は480pxです。透過 PNG のアルファを維持してください。
- ItemCreation → VisualAssetQuery → 不足画像の送信 → CreateOrigamiItemPayload の順に処理します。画像は SHA-256 で再利用し、アイテム化時にローカル CP 原本は送信しません。サバイバルではサーバー側で紙を1枚消費し、クリエイティブでは消費しません。
- 同梱作品は `src/main/resources/assets/origamimod/origami/gallery.json` と同階層の CP、photos/ で管理。折り鶴、Creeper、六嶋大智さんの丙午・カブトムシ・蛇使い座1.1の計5作品。後者3作品には写真があります。原本とバイト単位で一致する CP に登録情報を引き継ぎます。追加時は公開・再配布・再編集の許可を確認します。
- GUI 文言は `src/main/resources/assets/origamimod/lang/` の ja_jp.json と en_us.json を合わせて更新します。

## 直近の変更と確認手順

作業台の一部の成功操作に製図台系の音、投影台の起動・停止・切り替えにビーコン系の音を追加しました。完成写真の直接設置は Config.java で定義し、OrigamiMod で SERVER 設定として登録しています。

`config/origamimod-server.toml`（開発時は `run/config/` 配下）を確認してください。ワールド側の serverconfig に上書き設定がある場合はそちらも確認します。

```toml
[placement]
allowPhotoPlacement = false
```

1. 初期値の OFF で、完成写真の直接アイテム化・設置ができず、投影台では写真が表示できることを確認します。
2. ON にしてワールドを開き直し、保存済み作品の写真画面で写真を選び、アイテム化します。紙の消費、半透明プレビュー、壁・床・天井への設置を確認します。
3. 写真アイテムを手元に残して OFF に戻します。新規設置とプレビューが無効になり、すでに設置した写真が残ることを確認します。
4. マルチでは別プレイヤーからの表示、再接続後の画像取得、同じ作品を再度作成した際の画像再利用も確認します。

写真アイテムは PHOTO_WORK に作品 UUID を保持します。作成時のサーバー判定、OrigamiItem.useOn、PlacementPreview の条件を揃えてください。画像と作品の対応はクライアントの申告に依存するため、改造クライアントが送る画像の由来までサーバーが保証する仕組みはありません。

## 検証状況と次の候補

670a19e の変更内容は開発者がゲーム内で確認済みです。引き継ぎ時に Gradle build と `checks/PhotoPlacementCheck.java` の単体確認が成功しました。Gradle の test は NO-SOURCE です。checks/ の検証は別途、main の runtimeClasspath でコンパイルし、対象の main をアサーション有効（-ea）で実行します。

次の候補は、通信版24の専用サーバーで上記の確認を行うこと、配布 JAR だけで起動確認すること、投影台にスライドショーやレッドストーン制御を追加することです。今回は新たな実機・専用サーバー検証は行っていません。

作業後は変更点、テスト結果、未確認範囲、ゲーム内の操作と期待結果を簡潔に報告してください。バグ修正時は発生の仕組みも一言添え、コミットとプッシュは依頼に合わせて行ってください。
