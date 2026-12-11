# SlotMachine

Minecraft Paper / Folia (26.x) 向けの仮想マップスクリーン型スロットマシンプラグインです。

## 特徴

- **PacketEvents による仮想マップ描画**: 実体のアイテム額縁を占有せず、PacketEvents 経由で 128x128 の高頻度リール描画・クリック座標判定を実行
- **トレイメダルの Display 演出**: 50 枚クレジット上限を超えたメダルをパケットベースの `ItemDisplay`（金塊の山）と `TextDisplay`（枚数表示）で下皿に演出
- **Folia 完全対応**: `AsyncScheduler` / `RegionScheduler` / `EntityScheduler` を用いたリージョンスレッド安全な設計
- **ジャグラー風ゲームロジック**: 3リール・5ライン判定・設定1〜6・GOGOランプ告知・BIG/REGボーナス・4.1秒ウェイト・音ブロックBGM/SE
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
| `/sm give <admin_wand\|setting_wand\|placer> [player]` | 管理者用専用アイテムを付与 | `slotmachine.admin` |
| `/sm medal list` | 貯メダル一覧を表示 | `slotmachine.admin` |
| `/sm medal get <player>` | 貯メダル残高を確認 | `slotmachine.admin` |
| `/sm medal add\|remove\|set <player> <amount>` | 貯メダル残高を変更 | `slotmachine.admin` |
| `/sm machine list` | 設置済みスロット台一覧を表示 | `slotmachine.admin` |
| `/sm machine remove <uuid>` | スロット台を撤去 | `slotmachine.admin` |
| `/sm reload` | `config.yml` と `messages.yml` を再読み込み | `slotmachine.admin` |

### 管理者アイテム用サブ権限

いずれもデフォルトは `op` で、`slotmachine.admin` の子権限として自動的に付与されます。

- `slotmachine.admin.wand`: 管理ステッキ（`admin_wand`）で管理メニューを開く権限
- `slotmachine.admin.setting`: 設定変更ステッキ（`setting_wand`）で設定を切り替える権限
- `slotmachine.admin.place`: スロット台設置アイテム（`placer`）で台を設置する権限

## 設置・管理方法

1. `/sm give placer` で **スロット台設置アイテム (JUGGLER)** を取得し、ブロックの側面（東西南北）を右クリックすると、その位置にスロット台を直接設置できます。
2. `/sm give admin_wand` で **管理ステッキ** を取得し、設置済みの台を右クリックすると、設定（1〜6）・デバッグ表示・RAM リセット・撤去などの管理メニューを開けます。
3. `/sm give setting_wand` で **設定変更ステッキ** を取得すると、Shift+右クリックで `1〜6 / ランダム` を切り替え、台を右クリックするだけで設定をワンクリック変更できます。

## ビルド方法

```bash
./gradlew test shadowJar
```

ビルド成果物は `build/libs/SlotMachine.jar` に出力されます。
