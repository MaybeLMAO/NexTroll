# NexTroll

A Paper plugin for Minecraft 1.21.11 with harmless, moderation, and extreme cosmetic prank effects plus a vanish-style ghost mode. Requires Java 21 or newer and Paper 1.21.11.

## Build and install

Build with Maven (`mvn package`) and copy `target/nex-troll-1.0.0.jar` to the server's `plugins/` directory. Restart the server, then edit `plugins/NexTroll/config.yml` as desired.

## Commands and permissions

- `/troll` — opens the player selector (`nex.troll`). Select a player, category, then effect.
- `/troll player <name> <effect> [duration]` — directly apply an effect by its listed key or display name. The optional duration is seconds (`45`, `45s`) or minutes (`2m`), up to 1 hour.
- `/troll random <name> [duration]` — choose a random enabled effect the sender is allowed to use.

In the menu, the clock in the effects screen sets the duration (left-click longer, right-click shorter; "Default" uses `config.yml`).
- `/troll list` — list enabled effects and categories.
- `/troll stop <name>` — stop all active effects on a target.
- `/undotroll` — stop effects on the most recent target you selected or commanded.
- `/ghost` — toggle ghost mode (`nexghost.use`).
- `/pickupoff` — toggle item pickup while ghosted (`nexghost.use`).

`nextrolls.dev` lets you troll yourself for testing (you appear first in the player menu, and `/troll player <your name> <effect>` works), even if you have the exempt permission; it does not bypass other players' exemption. `nex.troll.moderation` unlocks Moderation effects; `nex.troll.extreme` unlocks Extreme effects. `nex.troll.exempt` protects a player from troll effects. `nex.troll.notify` shows staff a notice whenever someone applies a troll (never to the target). Ghosts are hidden from viewers unless they have `nex.ghostshow`.

## Safety behavior

All effects are temporary and are undone when they end, on `/undotroll`, `/troll stop`, logout, death, or plugin shutdown. Fake ban/disconnect/countdown effects never ban or kick; no effect damages players or deletes items. The target gets no notice that they were trolled, before, during or after; only the sender and staff with `nex.troll.notify` are told.

**Room trolls** (The Backrooms, Infinite Hallway, The Trial, Jail Cell, Time Out, Void Experience, The Execution) build a fully sealed scene (floor, walls and ceiling) in a verified empty patch of sky above the target, then teleport them in. While inside, the target takes no damage, cannot break or place blocks, drop items, or leave by ender pearl, chorus fruit, or teleport commands, and walking or noclipping out puts them back at the start. Mobs cannot spawn inside. When the scene ends the target returns to where they were and every block is restored. Scenes are also written to `plugins/NexTroll/active-scenes.yml`, so after a crash the next start removes leftover blocks and sends the player home when they join.

- The Backrooms: a random yellow maze with flickering lights.
- Infinite Hallway: a hotel corridor that loops seamlessly; walking either way never reaches an end.
- The Trial: a courtroom with a judge, prosecutor and a jury wearing other online players' skins; a scripted trial ends in a verdict.
- Jail Cell / Time Out: a stone prison cell with a guard, or a padded white room with a sign, each with a countdown.
- Void Experience: a pitch-black shaft the target falls down forever without landing.
- The Execution: a dark hall with an executioner and a crowd; the target is frozen through a countdown, then "executed" (blindness and a title, no damage).

**NPC trolls** (Fake Herobrine, Herobrine Stalking, The Watcher, judges, guards, crowds) use Paper mannequins that only the target can see. The Watcher wears the target's own skin. Chickens, the fake diamond, the creeper and other spawned entities are also visible only to the target, invulnerable, never saved to disk, and drop nothing.

**Client-side tricks**: Slippery Feet, Phantom Blocks, Ghost Blocks and Fake World Reset change how blocks look to the target only (the real world is untouched) and are reverted when the effect ends.

Other effects use real mechanics: Tiny/Giant Player change the player's scale attribute, Reverse Controls inverts movement keys, Floating uses levitation (fall damage is cancelled afterwards), Villager Language rewrites the target's chat, Fake CAPTCHA freezes the target until they type the code, Lag Simulator and Fake AntiCheat rubber-band the target to where they stood a moment ago, and Inventory Shuffle really reorders the main inventory (no item is added or removed; the original order is put back at the end if the player has not moved anything).

Ghost mode hides the player from viewers without `nex.ghostshow`, removes them from those viewers' tab lists, suppresses ordinary join/quit messages, hides movement particles from those viewers, allows brief door phasing, and opens container inventories without the normal interact click. `/pickupoff` toggles item pickup off/on while ghosted. Ghost state is cleared on quit/restart; it is not a permanent disguise.

## Configuration

`config.yml` controls cooldown, default effect duration, per-effect durations (`trolls.durations`), exemptions, history logging, per-effect enablement, ghost message behavior, and chest/door behavior. Scripted scenes (The Trial, The Execution) time their steps to the configured duration, so very short durations cut them off. This plugin uses server-side Paper APIs only (no client mod or resource pack). Server API limitations mean chest sounds may still be audible to nearby players, and door phasing briefly opens the actual door before restoring it.
