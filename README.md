# SlotMachine

Minecraft Paper / Folia (26.x) 向けの仮想マップスクリーン型スロットマシンプラグインです。

## 特徴

- **PacketEvents による仮想マップ描画**: 実体のアイテム額縁を占有せず、PacketEvents 経由で 128x128 の高頻度リール描画・クリック座標判定を実行
- **Folia 完全対応**: `AsyncScheduler` / `RegionScheduler` / `EntityScheduler` を用いたリージョンスレッド安全な設計
- **ジャグラー風ゲームロジック**: 3リール・5ライン判定・設定1〜6・GOGOランプ告知・BIG/REGボーナス・音ブロックBGM/SE
- **貯メダル & 景品交換**: H2 / MySQL データベースによる永続化、日次引き出し上限、ページネーション対応の景品交換所、特殊景品の換金所
- **外部化されたメッセージ**: `messages.yml` (MiniMessage) で全メッセージをカスタマイズ可能

## 必要環境

- **サーバー**: Paper または Folia 26.x+ (Java 25+)
- **必須プラグイン**:
  - [PacketEvents](https://modrinth.com/plugin/packetevents)
  - [Vault](https://www.spigotmc.org/resources/vault.34315/) + 経済プラグイン

## コマンド・権限

| コマンド | 説明 | 権限 |
| :--- | :--- | :--- |
| `/sm prize_menu [player]` | 景品交換所を開く | `slotmachine.purchase` (`admin` で他者指定可) |
| `/sm exchange [player]` | 特殊景品換金所を開く | `slotmachine.purchase` (`admin` で他者指定可) |
| `/sm medal list` | 貯メダル一覧を表示 | `slotmachine.admin` |
| `/sm medal get <player>` | 貯メダル残高を確認 | `slotmachine.admin` |
| `/sm medal add\|remove\|set <player> <amount>` | 貯メダル残高を変更 | `slotmachine.admin` |
| `/sm machine list` | 設置済みスロット台一覧を表示 | `slotmachine.admin` |
| `/sm machine remove <uuid>` | スロット台を撤去 | `slotmachine.admin` |
| `/sm reload` | `config.yml` と `messages.yml` を再読み込み | `slotmachine.admin` |

## 設置方法

1. 壁面に空の額縁（または輝く額縁）を設置します。
2. `slotmachine.admin` 権限を持った状態で **ブレイズロッド** を手に持ち、額縁を右クリックして作成メニューから台を作成します。
3. 作成後の台をブレイズロッドで右クリックすると、設定（1〜6）・デバッグ表示・リセット・撤去などの管理メニューを開けます。

## ビルド方法

```bash
./gradlew test shadowJar
```

ビルド成果物は `build/libs/SlotMachine.jar` に出力されます。
