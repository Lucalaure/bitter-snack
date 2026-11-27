# Bitter Snack

A reverse Poké Snack for Cobblemon 1.8.4 (Fabric, MC 1.21.1). Its bait seasonings make the matching
Pokémon *less* likely to spawn nearby, for natural spawns and for spawns from a nearby Poké Snack.

## How it works
- **Recipe** (`data/bittersnack/recipe/campfire_pot/bitter_snack.json`): the Poké Snack recipe with the two
  honey bottles replaced by poisonous potatoes. Takes up to 3 bait seasonings. Change it with a datapack.
- **Seasonings**: the `bitter_bait` processor runs Cobblemon's own `BaitSeasoningProcessor` and stores the bait IDs
  in `bittersnack:bitter_bait`, so seasonings from other mods and datapacks work automatically.
- **Inversion** mirrors Cobblemon's `SpawnBaitInfluence` exactly:
  - first `cobblemon:typing` effect only: matching species ×(1/value)
  - first matching `cobblemon:egg_group` effect: ×(1/value)
  - first `cobblemon:ev` effect: species that **yield** that EV are removed (or capped, see `evMode`)
  - everything else (shiny, IV, nature, bite time, level, rarity bucket and so on) is ignored, as are values ≤ 1
- **Hook**: one `SpawningInfluenceDetector` added to `SpawningInfluenceDetector.detectors`. Cobblemon asks it for
  every spawn zone, whether the player spawner or a Poké Snack's spawner built it. No mixins.
- **Lifetime**: nothing eats it. It disappears after `durationMinutes` of game time and drops nothing.
- **Weights are relative.** Lowering fire types makes everything else relatively more likely. If a Poké Snack
  boosts fire ×10 and a Bitter Snack cuts fire ÷10, they cancel out. Pair them with *different* seasonings.

## Config (`config/bittersnack.json`)
| key | default | meaning |
|---|---|---|
| `radius` | 16 | blocks from the Bitter Snack to a spawn position |
| `durationMinutes` | 20.0 | lifetime in game-time minutes; 0 = forever |
| `maxReduction` | 10.0 | total reduction at one position never goes below 1/this |
| `affects` | `BOTH` | `BOTH`, `NATURAL` or `SNACK` |
| `evMode` | `REMOVE` | `REMOVE` (weight 0) or `CAPPED` (strongest allowed reduction) |

`/bittersnack reload` re-reads the file.

## Build
```powershell
./gradlew build
```
The mod jar goes to `build/libs/bittersnack-0.1.0.jar`. Cobblemon and fabric-language-kotlin must be installed alongside it.

## Test in the dev client
```powershell
./gradlew runClient
```
1. Make a creative world. Craft a Bitter Snack in a Campfire Pot with, for example, an Occa Berry (Fire) as seasoning.
   Hover it and hold Shift to see what it reduces.
2. Place it. `/bittersnack info` lists nearby Bitter Snacks, whether they cover you, their effects and time left.
3. **Natural spawns**: `/bittersnack compare natural common` prints every species' odds at your position,
   without and then with Bitter Snacks, plus the weight factor (red = reduced). Cobblemon's own
   `/checkspawn common` also includes the Bitter Snack.
4. **Snack spawns**: place a Poké Snack within 24 blocks and run `/bittersnack compare snack common`.
   It runs the snack's own spawner with and without Bitter Snacks.

Commands need permission level 2 (cheats on in single player).

## Automated tests
```powershell
./gradlew runGametest
```
This starts a test server with Cobblemon and runs 36 GameTests (`src/gametest`). They cover:
- how seasonings are read (same IDs as Cobblemon's processor; first type only; first matching egg group; EV; ignored effects)
- combining several Bitter Snacks (cap, radius boundary, EV modes)
- the real natural spawner and the real Poké Snack spawner: every spawn detail's weight is checked against
  a hand-computed expectation, with and without Bitter Snacks
- natural/snack toggles, a snack that cancels a matching Poké Snack, expiry, tracking and save/load

**Coverage note:** Cobblemon picks each species by its *highest* weight anywhere in the spawn zone. A Bitter Snack
only reduces a species if it covers every spot in that zone where the species can spawn. With the default radius
of 16, it fully affects a Poké Snack up to about 5 blocks away (a snack's zone is 17×17×17).
