<div align="center">

# SoulBound

### 26 awakened powers · 26 blades · one server

Every player awakens a power from **A** to **Z**, forges a blade out of player heads,<br>
and unlocks a screen-filling **ultimate**.

![Version](https://img.shields.io/badge/version-1.0.0-8E24AA?style=for-the-badge)
![Minecraft](https://img.shields.io/badge/Paper-26.3-3C8527?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-25-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Discord](https://img.shields.io/badge/Discord-tf.void-5865F2?style=for-the-badge&logo=discord&logoColor=white)

[**Download**](../../releases/latest) &nbsp;·&nbsp; [How to use](#how-to-use) &nbsp;·&nbsp; [Commands](#commands) &nbsp;·&nbsp; [The 26 powers](#the-26-powers) &nbsp;·&nbsp; [Configuration](#configuration) &nbsp;·&nbsp; [Build from source](#build-from-source)

</div>

---

## Overview

SoulBound turns your SMP into a power-fantasy server. Nothing happens until **you** decide it is time: run `/awaken`, and every player picks a mystery card that decides their power. Forge the matching blade and the ultimate unlocks.

- **26 unique powers** (A-Z), each with a **normal ability** and an **ultimate**
- **Custom blades, relics and HUD icons** (needs the included resource pack)
- **Hand-crafted VFX** - slashes, domains, black holes, meteors, tentacles, boulders and more
- **Forge ritual** - a blade is crafted under the open sky and a beam strikes down from the sky to finish it
- **Player heads drop on death** and are the main crafting resource
- **Trust system** - `/sb trust <player>` and your abilities never touch that player
- **Fully configurable** balance, cooldowns, ultimate length and sounds

## Requirements

| | |
|---|---|
| Server | [Paper](https://papermc.io/) **26.3** |
| Java | **25** |
| Resource pack | `SoulBound-ResourcePack-1.0.0.zip` (included in every release) |

## Installation

1. Download **`SoulBound-1.0.0.jar`** and **`SoulBound-ResourcePack-1.0.0.zip`** from the [latest release](../../releases/latest).
2. Drop the `.jar` into your server's `plugins/` folder and start the server once. This creates `plugins/Soulbound/config.yml`.
3. Give players the resource pack - pick **one** way:
   - **Automatic (recommended):** upload the `.zip` somewhere with a *direct* download link, then set `resource-pack.url` (and `resource-pack.sha1`) in `config.yml` and run `/soulbound reload`.
   - **Server-wide:** set `resource-pack=` in `server.properties`.
   - **Manual:** players put the `.zip` in their `resourcepacks` folder and enable it.
4. *(Optional)* Tune the balance in `config.yml`, then `/soulbound reload`.
5. When your server is ready, run **`/awaken`**.

> [!NOTE]
> Updating from an older build? Delete the old `plugins/Soulbound/config.yml` once so the new, fully commented one is generated. Your `data.yml` (player powers) stays untouched.

## How to use

### 1. Awakening

Nothing awakens on join. Grind your SMP for as long as you like, then:

1. An operator types **`/awaken`**.
2. Everyone online without a power gets a countdown (`awaken-delay-seconds`, default 60 s). Players who join later get it on join. `/awaken off` stops it again.
3. Each player picks a **mystery card** in the Awakening GUI and receives their **Soul Relic**.

### 2. Forging your blade

Place a **Crafting Table under the open sky** (no roof, ceiling or blocks overhead) and fill the 3x3 grid:

| | | |
|:---:|:---:|:---:|
| Player Head | Netherite Sword | Player Head |
| *(empty)* | Netherite Upgrade Template | *(empty)* |
| Player Head | **Your Soul Relic** | Player Head |

- Heads must be **player heads** (any player, duplicates allowed).
- Take the blade from the result slot: the relic and sword spin around the table, a beam strikes from the sky, and the blade flies into your inventory.
- Forging **unlocks your ultimate**. `/powers forge` shows this recipe in-game.
- Players drop **their own head** when they die (by default only when another player kills them, see `heads.pvp-only`). There is no limit.

### 3. Using your abilities

Hold your **relic or blade in the main hand** and press your key:

| Key # | Keys |
|:---:|---|
| **1** | `Shift` + `F` |
| **2** | `Shift` + `Right-Click` |
| **3** | `Shift` + `R` |

Defaults: **normal ability = 2**, **ultimate = 1**. Change them with `/soulbound keybind normal <1|2|3>` and `/soulbound keybind ultimate <1|2|3>` (the two can never share a key).

> [!TIP]
> Minecraft has no server-visible "R" key, so key **3** listens for `Shift` + the **Drop** key (`Q` by default). Rebind *Drop Selected Item* to **R** in Minecraft's Controls and it behaves exactly like `Shift` + `R`. SoulBound items can never actually be dropped.

Abilities that target a single foe (marks, curses, cages, bolts...) always need that foe **under your crosshair** - they never pick a target for you.

**Several ultimates use plain clicks** (not sneaking) once they are active:

| Power | Ultimate | Controls |
|:---:|---|---|
| **G** | Event Horizon | Hold right-click until the cyan charge bar is full, aim at a foe, release to launch and smash them |
| **J** | Judgement Prison | Hold right-click on a prisoner, release at a full bar to free them |
| **K** | Kraken's Wrath | Right-click grabs the foe under your crosshair, left-click throws them |
| **M** | Trickster's Deck | Hold right-click to mark a player, release to throw a card |
| **O** | Abyssal Warden | Hold right-click until the bar is full to fire the sonic boom |
| **Q** | Cataclysm | Hold right-click until the bar is full, release to hurl a boulder |
| **W** | Silk Dominion | Right-click to pull every web-connected foe to you (sword hits tie the threads on) |
| **X** | Xiphos Legion | Right-click to loose the swords at the foe under your crosshair |
| **T** | Colossus | No extra key - the gauntlets punch every foe **you** hit |
| **Z** | Six Seals | Right-click a seal to select it (click another to switch), right-click an enemy to fire the selected seal |

Ultimates never change the time of day. When one is unleashed, the screen shows a glitching title: the caster's name in enchanting-table glyphs, and under it `unleashed <ultimate name>`.

### 4. The HUD

The action bar shows `[normal icon] READY      [ultimate icon] READY` using 52 custom pixel icons (26 normal + 26 ultimate). Icons dim while on cooldown and show the timer; the ultimate shows `LOCKED` until your blade is forged, then the remaining time while active.

### 5. Trusting friends

`/sb trust <player>` makes sure **your** abilities never affect that player. Works for everyone (no op needed). Remove someone with `/sb untrust <player>`, list them with `/sb trusted`.

## Commands

### Everyone

| Command | Description |
|---|---|
| `/soulbound help` &nbsp;(`/sb help`) | Show the command list |
| `/soulbound list blades` | Read-only GUI with all 26 blades and descriptions |
| `/soulbound keybind` | Show your keys |
| `/soulbound keybind normal <1\|2\|3>` | Set the key for your normal ability |
| `/soulbound keybind ultimate <1\|2\|3>` | Set the key for your ultimate |
| `/soulbound trust <player>` | Your abilities will never affect that player |
| `/soulbound untrust <player>` | Remove a player from your trusted list |
| `/soulbound trusted` | List the players you trust |
| `/powers` | Show your power |
| `/powers forge` | Show the blade recipe |

### Operators &nbsp;<sub>permission: `soulbound.admin` (default: op)</sub>

| Command | Description |
|---|---|
| `/awaken [off]` | Start (or stop) the server-wide Awakening |
| `/soulbound status` | Is the Awakening active? |
| `/soulbound awaken [player]` | Force-open the Awakening GUI |
| `/soulbound reroll [player]` | Roll a new power (animated, unlimited for ops) |
| `/soulbound set <player> <A-Z>` | Set a power instantly |
| `/soulbound remove [player]` | Remove a power |
| `/soulbound give <player> <relic\|blade> [A-Z]` | Give a relic or blade, e.g. `/soulbound give Steve blade A` |
| `/soulbound cd [player]` | Clear cooldowns |
| `/soulbound nocd [player]` | Toggle no-cooldown mode |
| `/soulbound stopult [player]` | End an active ultimate |
| `/soulbound list` | Show all 26 powers and who owns them |
| `/soulbound reload` | Reload `config.yml` |

## The 26 powers

Every power has a normal ability and an ultimate. Cooldowns are **45 s - 1 min 30 s** for normal abilities and **16 - 20 min** for ultimates; ultimates last 60 - 300 s. Full descriptions: **[POWERS.md](POWERS.md)**.

| | Power | Normal ability | Ultimate |
|:---:|---|---|---|
| **A** | The Aerial | Gale Slash | Tempest Sovereign |
| **B** | The Beast | Savage Leap | Primal Rampage |
| **C** | The Chrono | Rewind | Za Warudo |
| **D** | The Decay | Withering Touch | Rot Dominion |
| **E** | The Explosion | Detonate | Mass Detonation |
| **F** | The Flame | Flame Burst | Sun Sovereign |
| **G** | The Gravity | Singularity | Event Horizon |
| **H** | The Hunt | Mark the Prey | Wild Hunt |
| **I** | The Ice | Frost Nova | Glacial Era |
| **J** | The Jail | Cage | Judgement Prison |
| **K** | The Kraken | Tidal Lash | Kraken's Wrath |
| **L** | The Lightning | Thunderbolt | Raijin Descent |
| **M** | The Mischievous | Jester's Mark | Trickster's Deck |
| **N** | The Null | Void Rift | Void Eclipse |
| **O** | The Oblivion | Warden's Gaze | Abyssal Warden |
| **P** | The Paragon | Imbue | Grandmaster's Forge |
| **Q** | The Quake | Fissure | Cataclysm |
| **R** | The Reversal | Riposte | Reckoning |
| **S** | The Shadow | Shadow Step | Umbral Pursuit |
| **T** | The Titan | Gauntlet Slam | Colossus |
| **U** | The Undying | Last Stand | Legion of the Fallen |
| **V** | The Vampire | Blood Drain | Crimson Moon |
| **W** | The Warden | Web Shot | Silk Dominion |
| **X** | The Xiphos | Phantom Volley | Xiphos Legion |
| **Y** | The Yggdrasil | Root Snare | Thornheart |
| **Z** | The Zero | Unravel | Six Seals |

## Configuration

Everything lives in [`config.yml`](src/main/resources/config.yml) and is reloaded with `/soulbound reload`.

| Option | Default | What it does |
|---|:---:|---|
| `awaken-delay-seconds` | `60` | Countdown before the Awakening GUI opens |
| `force-reopen-gui` | `true` | Re-open the GUI if a player closes it without choosing |
| `affect-all-mobs` | `true` | `false` = abilities only hurt players and hostile mobs |
| `heads.pvp-only` | `true` | Heads drop only when another player kills the victim |
| `balance.damage` / `duration` / `range` | `1.0` | Global multipliers for every power |
| `cooldown-multiplier` | `1.0` | Multiplier for normal-ability cooldowns |
| `ultimate-cooldown-multiplier` | `1.0` | Multiplier for ultimate cooldowns |
| `ultimate-min-seconds` / `ultimate-max-seconds` | `60` / `300` | Every ultimate is clamped between these lengths |
| `custom-sounds` | `true` | `false` = vanilla sounds instead of the resource pack's |
| `resource-pack.url` / `sha1` | *(empty)* | Send the resource pack to players on join |
| `sky.*` | all off | Optional rain / screen tint during ultimates - leave the section in place |

Player data is stored in `plugins/Soulbound/data.yml`.

## Build from source

Requirements: **JDK 25** and **Maven**.

```bash
git clone https://github.com/<your-username>/SoulBound.git
cd SoulBound
./build.sh          # Linux / macOS   (Windows: build.bat)
```

| Output | Path |
|---|---|
| Plugin | `target/SoulBound-1.0.0.jar` |
| Resource pack | `SoulBound-ResourcePack-1.0.0.zip` |

No local setup? Push to GitHub: the included **GitHub Action** builds both files on every push, and pushing a tag like `v1.0.0` publishes them as a Release.

Regenerate the resource pack assets with `python3 tools/gen_assets.py` (needs Pillow) and the power list with `python3 tools/make_docs.py`.

<details>
<summary><b>Project structure</b></summary>

```
SoulBound/
├─ src/main/java/dev/soulbound/   plugin source (powers, ultimates, VFX, commands)
├─ src/main/resources/            plugin.yml, config.yml
├─ resourcepack/                  custom items, models, HUD icons, sounds
├─ tools/                         asset and docs generators (Python)
├─ POWERS.md                      all 26 powers in detail
├─ build.sh / build.bat           one-command build
└─ .github/workflows/build.yml    CI build + release
```

</details>

## Credits

**SoulBound** is created and maintained by **tf.void**.

Found a bug or have an idea? Open an issue, or message **`tf.void`** on Discord.

<div align="center">
<br>
<sub>SoulBound 1.0.0 &nbsp;·&nbsp; made by <b>tf.void</b></sub>
</div>
