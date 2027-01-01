# Changelog

## Unreleased

- Shorter player messages, all now fit on one chat line (the longest is 317 px): the help lines, the busy refusal, and the called-off, didn't-start, room-setup, room-closed and away-at-the-end lines. The called-off and didn't-start lines still say nobody wins or loses, and the help still says every Mobbit comes back at full health, now on a line of its own. Unit tests and the leak check passed on the first pass; CI runs the build for the follow-up. Not tested: the bot suite (it checks none of these strings) and a real game client.
- **Matches at once stay in their own rooms (K1181).** Up to 64 moshpits run at once, each in its own room 256 blocks from the next, and a freed room is used again. A player in a match can't be teleported anywhere else in the arena, admins included, and anyone who walks or falls out of their room is put back on their watching spot, so nobody wanders into another match or drops into the void. A full arena still refuses the next match with "Every arena room is in use. Try again in a bit.", and now logs it.
- **Nobody is in two matches,** and nobody fights themselves, checked in one place (`Seats`). Ending a match only lets go of that match's own players.
- **Both return spots are saved, or neither.** Before, if the second player's spot couldn't be written, the first player's was left on disk and would have moved them on their next join for a match that never started.
- **Health and hunger come home unchanged.** Natural healing is off in the arena world and food changes there are cancelled (players already took no damage).
- **A trip into the room that fails calls the match off** and sends both home, instead of leaving one player in adventure mode outside the arena.
- **No start from inside the arena:** a match never saves a spot in the arena as someone's way home.
- Tested: 36 unit tests (16 new: `RoomsTest`, `SeatsTest`, `OriginsTest`). The bot suite, with Mobbits 0.14.0 and Posse 0.12.0, passed 72 of 72 on throwaway Paper 26.1.2 and 26.2. Its new sections run two matches at once (separate rooms 256 blocks apart, a teleport into the other room refused, a stray put back, `/kill` in the arena doing nothing, one match ended by an admin while the other carries on, the freed room reused) and stop the server with both running (all four home on their own blocks with the same items, health, food and game mode). On 26.3 bots can't use a block, so only the setup checks ran (4 of 4). Not tested: 65 matches at once with bots (unit-tested), a plugin disable on its own (same code as a server stop), a trip into the room that another plugin refuses (read only), the new bot checks against the old jar to see them fail first, and anything in a real game client.

## 0.3.0 (2026-12-04)

- **MobShowdown is now MobbitMoshpit (D461, D463), for Mobbits 0.14.0.** The plugin, jar (`MobbitMoshpit-0.3.0.jar`), data folder (`plugins/MobbitMoshpit`), command (`/mobbitmoshpit`), permissions (`mobbitmoshpit.challenge`, `mobbitmoshpit.admin`), arena world (`mobbitmoshpit_arena`), room design namespace (`mobbitmoshpit:<name>`), test crouch flag and Java package (`com.extantape.mobbitmoshpit`) take the new name, with no alias (D194). It depends on `Mobbits` and calls Mobbits API version 3 (`MobbitsApi`), so it needs Mobbits 0.14.0 and the two jars swap together.
- **Players read Mobbit,** as in Mobbits (D456, D457): chat, the dialog, config comments and the README say Mobbit and Wayhaven. A match is a moshpit now (Moshpit! on the title, the dialog and refusals), at the owner's pick on 2026-12-04.
- **The plugin description is plain.** The tagline borrowed from a creature-collecting game is gone from `paper-plugin.yml` and the README.
- **Upgrading from 0.2.x:** with the server stopped and a backup taken, rename `plugins/MobShowdown` to `plugins/MobbitMoshpit`, the world folder `mobshowdown_arena` to `mobbitmoshpit_arena` (and `arena-world` in its config), `<main world>/generated/mobshowdown` to `<main world>/generated/mobbitmoshpit`, and the permissions `mobshowdown.challenge` and `mobshowdown.admin` to `mobbitmoshpit.challenge` and `mobbitmoshpit.admin`. The full checklist is in the README.
- The bot suite's environment variables are `MMP_TEST_...` now.
- **A release tag is refused unless the README has the basics** (D454): `scripts/readme-check.sh`, the same script Mobbits and Waycave run, is now the first step of the release workflow.
- Tested: 20 unit tests; the bot suite with Mobbits 0.14.0 and Posse 0.12.0 on Paper 26.1.2 and 26.2 (46 of 46 each). On 26.3 the suite now stops after its setup checks (4 of 4), since bots can't use the Wayhaven there. Not tested: moving a real arena world and saved designs to the new names, and anything in a real game client.

## 0.2.1

- **LevelledMobs leaves fighters alone.** LevelledMobs 4 levels every mob by default, so a stand-in in the ring got LevelledMobs' extra health, damage and speed and a second, different level in its nametag beside the match's own `Lv` label. Each fighter is now marked with LevelledMobs' own opt-out key, `levelledmobs:nolevel`, before it enters the world. Nothing changes without LevelledMobs, and no LevelledMobs setting is needed. Fighters are never saved with the world, so there are no old levelled ones to fix.
- Tested: unit tests (`./gradlew clean build`, including the key's exact name). The bot suite gains a check when `MSD_TEST_LM` names a LevelledMobs jar: during a real match, a fighter carries the key and has no LevelledMobs level. The full suite passed 48 of 48 on throwaway Paper 26.1.2 with LevelledMobs 4.5.3.2, MobSquad 0.13.1 and Posse 0.11.2. Not tested: 26.2 and 26.3 with this change, and a real game client.

## 0.2.0

Works with Posse 0.11.0 (formerly Mayor); the Mayor name is no longer recognized (D196, D292).

- **The config key `require-mayor` is now `require-posse`.** It still defaults to true. The old key is not read, so a config that still has `require-mayor: false` gets the default, true, and challenges stay off without Posse. Rename the key before the first start if you meant it to be false.
- The plugin looks for the plugin `Posse` and its `com.extantape.posse.api.ReachService`. An old Mayor jar is ignored. Without Posse (and `require-posse` true), challenges are refused, with the same answer as any other refusal.
- The soft dependency in `paper-plugin.yml` is `Posse`. The log lines, README and decisions say Posse.
- Tested: unit tests (including that the old key is ignored); the bot suite with the real Posse 0.11.0 jar and MobSquad 0.9.0 on throwaway Paper 26.1.2 (46/46). On 26.2 it also passed 46/46. Not tested: a bot run with no Posse jar at all (the unit tests cover the refusal), a real game client, a live server.

## 0.1.2 and earlier

See `docs/decisions.md` and the git history.
