# ✦ Souls Mod — Fabric 1.20.4

A soul-based survival mod where players collect, steal, and lose souls.

---

## 📦 Installation

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 1.20.4
2. Install [Fabric API](https://modrinth.com/mod/fabric-api)
3. Drop `souls-mod-1.0.0.jar` into your `mods/` folder

### Building from Source
```bash
./gradlew build
# Output: build/libs/souls-mod-1.0.0.jar
```

---

## ✦ Soul System

| Souls | State |
|-------|-------|
| 1 | Minimum — cannot drop further. Gets Nausea every 10 min |
| 2 | Below threshold — no ability |
| 3 | **Ability unlocked!** Choose one on first join |
| 4 | Extra soul |
| 5 | Maximum — **Immune to all bad potion effects** |

### Rules
- Everyone **starts with 3 souls** on first join
- **Killing a player** steals 1 soul from them and gives it to you
- **Dying to natural causes** (fall, fire, mobs, etc.) → no soul loss
- **At 1 soul**, you cannot lose more — your soul drops as an item instead if killed
- **At 5 souls**, you cannot gain more — excess soul drops as an item on the ground
- Soul items can be picked up and right-clicked to absorb them

---

## ⚔️ Abilities

When you first join, you choose **one permanent ability** (cannot be changed):

| # | Ability | Description |
|---|---------|-------------|
| 1 | **Hero of the Village V** | Passive — permanent Hero of the Village effect |
| 2 | **Dash** | Active — dash 7 blocks in your look direction (2 min cooldown) |
| 3 | **Speed I** | Passive — permanent Speed I |

- Abilities are **active only at 3+ souls**
- Drop below 3 souls → ability deactivates
- Regain 3+ souls → ability reactivates automatically

---

## 🎮 Commands

| Command | Description |
|---------|-------------|
| `/ability choose <1\|2\|3>` | Choose your ability (first time only) |
| `/ability info` | View your current soul count and ability status |
| `/ability dash` | Use your dash ability (if chosen) |
| `/souls` | Quick soul & ability summary |
| `/givesouls <player> <amount>` | **Admin** — adjust soul count |

---

## 🔮 Soul Item

The **Soul** item (`soulsmod:soul`) is a physical collectible:
- Glows purple
- Right-click to absorb (adds 1 to your soul count)
- Drops from players killed at 1 soul or from players at max souls

---

## 📋 Summary of Effects

| Souls | Nausea | Ability | Immunity |
|-------|--------|---------|----------|
| 1 | ✓ Every 10 min | ✗ | ✗ |
| 2 | ✗ | ✗ | ✗ |
| 3–4 | ✗ | ✓ Active | ✗ |
| 5 | ✗ | ✓ Active | ✓ All bad effects |
