# SlotMachine

Minecraft Paper / Folia (26.x) 向けの仮想マップスクリーン型スロットマシンプラグインです。

## 特徴

- **拡張可能な機種抽象化アーキテクチャ**: 名前空間付きキー（例：`slotmachine:juggler`）による `SlotMachineRegistry` と `SlotMachineType` / `SlotMachineEngine` / `SlotMachineRenderer` により、別ゲーム性のスロット機種を追加可能
- **PacketEvents による仮想マップ描画**: 実体のアイテム額縁を占有せず、PacketEvents 経由で 128x128 の高頻度リール描画・クリック座標判定を実行
- **トレイメダルの Display 演出**: 50 枚クレジット上限を超えたメダルをパケットベースの `ItemDisplay`（金塊の山）と `TextDisplay`（枚数表示）で下皿に演出
- **Folia 完全対応**: `AsyncScheduler` / `RegionScheduler` / `EntityScheduler` を用いたリージョンスレッド安全な設計
- **ジャグラー風ゲームロジック (`slotmachine:juggler`)**: 3リール・5ライン判定・設定1〜6・GOGOランプ告知・BIG/REGボーナス・4.1秒ウェイト・音ブロックBGM/SE
- **2D物理ぱちんこ (`slotmachine:pachinko`)**: 釘・ヘソ・電チュー・アタッカー上の2D物理玉挙動、設定1〜6付き甘デジ/ライトST（右打ち4R/10R大当たり＋ST30回転）、メダル⇔玉レート換算（デフォルト1メダル=5玉）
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
| `/sm prize_menu [player]` | 景品交換所を開く | `slotmachine.purchase`（他者指定: `slotmachine.prize_menu.others`） |
| `/sm exchange [player]` | 特殊景品換金所を開く | `slotmachine.purchase`（他者指定: `slotmachine.exchange.others`） |
| `/sm give <admin_wand\|setting_wand> [player]` | 管理ステッキ / 設定変更ステッキを付与 | `slotmachine.give` |
| `/sm give placer [<type> [player]]` | スロット台設置アイテムを付与（省略時はデフォルト機種、他者へ付与する場合は `<type>` の指定が必須） | `slotmachine.give` |
| `/sm medal list` | 貯メダル一覧を表示 | `slotmachine.medal.list` |
| `/sm medal get <player>` | 貯メダル残高を確認 | `slotmachine.medal.get` |
| `/sm medal add <player> <amount>` | 貯メダル残高を加算 | `slotmachine.medal.add` |
| `/sm medal remove <player> <amount>` | 貯メダル残高を減算 | `slotmachine.medal.remove` |
| `/sm medal set <player> <amount>` | 貯メダル残高を設定 | `slotmachine.medal.set` |
| `/sm machine list` | 設置済みスロット台一覧を表示 | `slotmachine.machine.list` |
| `/sm machine remove <uuid>` | スロット台を撤去 | `slotmachine.machine.remove` |
| `/sm reload` | `config.yml` と `messages.yml` を再読み込み | `slotmachine.reload` |

### その他の権限・親権限

- `slotmachine.play`（デフォルト `true`）: スロット台のプレイ
- `slotmachine.wand`（デフォルト `op`）: 管理ステッキ（`admin_wand`）で管理メニューを開く・操作する権限
- `slotmachine.setting`（デフォルト `op`）: 設定変更ステッキ（`setting_wand`）で設定を切り替える権限
- `slotmachine.place`（デフォルト `op`）: スロット台設置アイテム（`placer`）で台を設置する権限
- `slotmachine.medal`（デフォルト `op`）: `slotmachine.medal.*` を一括付与する親権限
- `slotmachine.machine`（デフォルト `op`）: `slotmachine.machine.*` を一括付与する親権限
- `slotmachine.admin`（デフォルト `op`）: 上記すべての管理用権限を子権限として一括付与する親権限

## 設置・管理方法

1. `/sm give placer [<type> [player]]` で **スロット台設置アイテム** を取得し、ブロックの側面（東西南北）を右クリックすると、その位置にスロット台を直接設置できます（Shift+右クリックで登録済み機種を切り替えられます）。
2. `/sm give admin_wand` で **管理ステッキ** を取得し、設置済みの台を右クリックすると、設定変更・デバッグ表示・RAM リセット・撤去などの管理メニューを開けます。
3. `/sm give setting_wand` で **設定変更ステッキ** を取得すると、Shift+右クリックで `1〜6 / ランダム` を切り替え、台を右クリックするだけで設定をワンクリック変更できます。

## ビルド方法

```bash
./gradlew test shadowJar
```

ビルド成果物は `build/libs/SlotMachine.jar` に出力されます。
