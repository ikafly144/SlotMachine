# SlotMachine

An interactive Japanese arcade plugin for **Paper**, **Purpur**, and **Folia** servers. Place playable **Pachislot (Illusion series)** and **2D Physics Pachinko** cabinets anywhere in your world alongside physical **Prize Counter** and **Exchange Booth** service windows—rendered cleanly on virtual map screens with zero block clutter.

## Requirements & Installation

- **Server**: Paper, Purpur, or Folia (**Minecraft 26.1 – 26.4**, **Java 25+**)
- **Required Plugins**:
  - [PacketEvents](https://modrinth.com/plugin/packetevents)
  - [Vault](https://www.spigotmc.org/resources/vault.34315/) + a Vault-compatible economy plugin

### Quick Start

1. Place `SlotMachine-<version>.jar` along with **PacketEvents**, **Vault**, and your economy plugin into your server's `plugins/` folder.
2. Start the server to generate `config.yml` (default locale, database, medal lending, prize & exchange rates) and `lang/` (`en_US.yml`, `ja_JP.yml`; messages automatically follow each player's Minecraft client language, and additional `lang/<locale>.yml` files are loaded on reload).
3. Adjust rates or custom prizes in `config.yml` if needed, then run `/sm reload`.

## Machines

| Machine | Type ID | Description |
| :--- | :--- | :--- |
| **Illusion** | `slotmachine:illusion` | 3-reel, 5-line classic pachislot with settings 1–6, `MAGIC! CHANCE` lamp announcements, BIG/REG bonuses, 4.1s wait, note-block BGM/SE, glowing screen, and 3D medal tray display. |
| **My Illusion V** | `slotmachine:my_illusion_v` | Balance-focused Illusion variant with centered `MAGIC! CHANCE` window, rainbow/step-up/character premium announcements, and dedicated bonus BGM & ending jingle. |
| **Funky Illusion 2** | `slotmachine:funky_illusion_2` | BIG-heavy Illusion variant with 3D emblem lamp, machinegun/eleki/drift premium effects, and dedicated bonus BGM & ending jingle. |
| **P WITHER BATTLE** | `slotmachine:wither_pachinko` | 2D physics pachinko with nails, start pocket, attacker, settings 1–6, 4R/10R right-shoot jackpots with 10-spin ST, glowing screen, and medal-to-ball conversion. |
| **P MINING RUSH** | `slotmachine:pachinko_mining` | Minecraft mining-themed Light-Middle LT pachinko (1/199) featuring first-person block digging, 2-stage RUSH (15 balls x 10 counts/R, 55% entry 3R -> Overworld Deepslate ST 30 at 1/27 [Gold Rush 6R 73% / Diamond Rush 10R 27%] -> Nether LT ST 50 at 1/25 ALL 10R), 3D pickaxe mechanism, entry Sakibare, in-spin reserve strike promotions, countdown premonitions, pseudo-continuous steps, cave biome zones, 3-act structure SP reaches, 7-digit rewrite & multi-line upgrades, PUSH mash/hold aura charge, zoom/shake light-flood block-break reveals, rainbow P-Flash instant wins, TNT explosion revivals, and 500-spin Yutime ceiling rescue (100-spin Deepslate RUSH long ST). |
| **Prize Counter** | `slotmachine:prize_counter` | Physical parlor-style service window. Click to open the paginated prize exchange menu using saved medals. |
| **Exchange Booth** | `slotmachine:exchange_booth` | TUC-style teller window. Click to cash out special prizes into Vault currency. |

### 2-Block Tall Mode (Compact Upper Data Counter & Slump Graph)

Illusion and Pachinko cabinets can be expanded vertically to **2 blocks tall** from the Admin Wand menu (when the block above the cabinet is open), mounting a compact parlor-style data counter above the cabinet:

- **Main View (Page 1)**: Displays `BB` / `HIT`, `RB` / `RUSH`, current games since last bonus (`NOW`), combined bonus probability, current net difference (`DIFF`), and a color-coded **slump graph** with a 0-line.
- **Detail & History Views (Pages 2–3)**: Click the upper panel to cycle through detailed statistics (`GAMES`, individual rates, `IN`, `OUT`, `DIFF`, `PAYOUT %`) and pachinko hit history.
- Slump graph history is persisted to the database and cleared when **Reset Stats & Chart** is used in the Admin Wand menu.

## How to Play

### Basic Flow

- **Lend / Withdraw / Cash Out**: Click the machine screen's buttons to buy medals with Vault currency, withdraw saved medals (subject to the daily limit in `config.yml`), or store your winnings back as saved medals.
- **Prize & Cash Exchange**: Visit a **Prize Counter** to redeem saved medals for special or custom prizes, and an **Exchange Booth** to convert special prizes back into currency.

### Seated Controls

Right-click an Illusion or Pachinko cabinet to sit down and play with your keyboard (press `Shift` to stand up):

- **Illusion**:
  - `W` — Pull the start lever
  - `A` / `S` / `D` — Stop the Left / Center / Right reel individually
  - `Space` — MAX BET (when idle) or stop reels sequentially (Left → Center → Right)
- **Pachinko**:
  - `A` / `D` — Adjust shooting strength / lane (left-shoot vs. right-shoot)
  - `Space` — Hold or press to launch balls

## Admin Setup

1. **Place Machines**: Run `/sm give placer [type]` to get a **Machine Placer**. `Shift + Right-click` to cycle between machine types, then `Right-click` any vertical block face (N/S/E/W) to place it.
2. **Manage Machines**: Run `/sm give admin_wand` and `Right-click` any installed machine to open the management menu (change setting, toggle debug view, toggle **2-Block Tall Mode**, reset RAM or **Stats & Chart**, or remove the machine).
3. **Quick Setting Change**: Run `/sm give setting_wand`, `Shift + Right-click` to select Setting `1–6` or `Random`, and `Right-click` a machine to apply it immediately.

## Commands & Permissions

Main command: `/slotmachine` (alias: `/sm`)

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/sm prize_menu [player]` | Open the Prize Counter menu | `slotmachine.command.prize_menu` (`slotmachine.prize_menu.others` for others) |
| `/sm exchange [player]` | Open the Exchange Booth menu | `slotmachine.command.exchange` (`slotmachine.exchange.others` for others) |
| `/sm give placer [<type> [player]]` | Give a Machine Placer (`<type>` required when specifying `[player]`) | `slotmachine.give` |
| `/sm give <admin_wand\|setting_wand> [player]` | Give an Admin Wand or Setting Wand | `slotmachine.give` |
| `/sm medal list` | List players' saved medal balances | `slotmachine.medal.list` |
| `/sm medal get <player>` | Check a player's saved medal balance | `slotmachine.medal.get` |
| `/sm medal add\|remove\|set <player> <amount>` | Modify a player's saved medal balance | `slotmachine.medal.add` / `remove` / `set` |
| `/sm machine list` | List all installed machines (including unloaded chunks) | `slotmachine.machine.list` |
| `/sm machine remove <uuid>` | Remove an installed machine by UUID | `slotmachine.machine.remove` |
| `/sm reload` | Reload `config.yml` and `lang/*.yml` | `slotmachine.reload` |

### Other Permissions

- `slotmachine.play` (default: `true`) — Play slot and pachinko machines
- `slotmachine.purchase` (default: `true`) — Use Prize Counter and Exchange Booth menus
- `slotmachine.place` / `slotmachine.wand` / `slotmachine.setting` (default: `op`) — Use the Placer, Admin Wand, and Setting Wand
- `slotmachine.medal` / `slotmachine.machine` / `slotmachine.admin` (default: `op`) — Parent permissions granting medal, machine, or all admin permissions

## License

- **Source Code** (`src/main/java/`, `src/test/java/`, build scripts, configuration, and language files): Licensed under the [GNU General Public License v3.0 (GPL-3.0-or-later)](LICENSE).
- **Bundled Graphic Assets** (`src/main/resources/assets/`): Licensed under [Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)](src/main/resources/assets/LICENSE).
- **Official Minecraft Textures**: Not included or redistributed in this repository or release JARs. Official client assets are fetched at runtime from Mojang's servers into the user's local cache and remain the property of Mojang AB / Microsoft.
