# 2D Chess Mod

![Logo](https://cdn.modrinth.com/data/cached_images/0e61feabeedbe55dd52d127e2698107a5efc469d.png)

A Fabric mod for Minecraft that adds a full 2D chess client in an in-game window — no crafting or building required.

Open the board menu with **`K`** (rebindable in **Controls**).

---

## Game Modes
- **vs Bot** — 8 difficulty levels from Wood (200) to Grandmaster (2200+).
- **Local (2P)** — play together on a single screen.
- **Online Multiplayer** — challenge players via the **Players** tab or `/chess invite <player>`. Players with the mod show a pawn icon next to their nametag, and the **Players** tab separates players with and without the mod. After accepting an invite, a 30-second **Match Voting** screen lets both players vote on the time control and side color (or click **"I'm Ready"** to start immediately).
- **Spectator Mode** — watch ongoing matches via the **Players** tab or `/chess spectate <player>`.

## Features
- **Time Controls:** Bullet, Blitz, Rapid, and Unlimited.
- **Premoves & Highlights:** queue multiple premoves while waiting for your opponent, with legal move hints and check highlights.
- **Two Input Styles:** drag & drop or click-to-move.
- **Right-Click Annotations:** draw arrows and highlight squares while holding RMB.
- **Move History:** full game notation with a **Copy Moves** button (available after the match finishes in Online mode).

<details>
<summary>Screenshots & GIFs</summary>

#### Time Controls
![Time Controls Menu](https://cdn.modrinth.com/data/cached_images/49bd9aba2c32e764728cf7d0be6dfc7a77b3bb5d.png)

#### Check Highlight
![Check Highlight](https://cdn.modrinth.com/data/cached_images/cff4cfa6675ec13b0b92ce87d6be2403fe52e64f.png)

#### Drag & Drop
![Drag and drop movement](https://cdn.modrinth.com/data/cached_images/bd16c822126135d68f88cb6700827466980e80ef.gif)

#### Click-to-Move
![Click-to-move](https://cdn.modrinth.com/data/cached_images/ff2e95a8474bc8f450acf69c8e6e9636cfc5df7b.gif)

#### Right-Click Arrows
![Right-click arrows](https://cdn.modrinth.com/data/cached_images/0873fb903a2ea313f80b78fcea62dd6c1775edf2.gif)

</details>

## Customization & Custom Piece Themes
Settings are accessible from the gear button in the chess UI or via **Mod Menu**:
- Board themes, custom HEX square colors, piece scale, coordinate display, and animation styles.
- Two sound packs: **Chess** and **Minecraft**.
- **Custom Piece Themes:** click **"Open Folder"** in settings, create a subfolder with your theme name, and put 12 PNG files inside (`w_pawn.png` / `wP.png` ... `b_king.png` / `bK.png` — see the generated `README.txt` for details). Missing textures automatically fall back to `pixeltheme`.

## Requirements
- Minecraft **1.21.1** (Fabric)
- [**Fabric API**](https://modrinth.com/mod/fabric-api) (required)
- [**Cloth Config**](https://modrinth.com/mod/cloth-config) (required)
- [**Mod Menu**](https://modrinth.com/mod/modmenu) (optional)

> **Client & Server:** works client-side for vs Bot and Local (2P); for Online Multiplayer and Spectating, the mod must also be installed on the server (vanilla clients can still join the server).

## Building from Source
```bash
./gradlew build
