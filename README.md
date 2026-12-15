# MobbitMoshpit

Friendly Mobbit battles for Paper, an add-on for Mobbits: a challenge both players accept, a standoff, then posses of up to five take turns in a private arena room. Players never take damage.

**Status:** early. The next release (unreleased, see the changelog) keeps matches at once apart: 36 unit tests, and the bot suite passed 72 of 72 on throwaway Paper 26.1.2 and 26.2 on 2026-12-11, including two matches at once and a server stop with both running (26.3: setup checks only, 4 of 4). 0.3.0 renames MobShowdown to MobbitMoshpit, for Mobbits 0.14.0 (MobSquad renamed); see Upgrading from 0.2.x below. 0.3.0 passed 20 unit tests and the bot suite with Mobbits 0.14.0 and Posse 0.12.0 on throwaway Paper 26.1.2 and 26.2 (46 of 46 each) on 2026-12-04. On 26.3 bots can't use a block, so they can't send a Mobbit out and only the setup checks run there (4 of 4). Earlier: 0.2.1, for Posse 0.11.0. 0.2.1 keeps LevelledMobs off match fighters; the suite passed 48 of 48 on Paper 26.1.2 with LevelledMobs 4.5.3.2 and Mobbits 0.13.1 (26.2 and 26.3 not rerun). The config key `require-mayor` is now `require-posse`, and the old key isn't read. The bot suite passed 46 of 46 on Paper 26.1.2 with Mobbits 0.9.0 and Posse 0.11.0 on 2026-11-25. Before that, 16 unit tests cover the rules, picks, design choice, match sides and config. A bot suite passes 46 of 46 checks on a throwaway Paper 26.1.2 server with Mobbits 0.9.0 and an earlier Posse build, 0.7.0 (0.1.2, 2026-11-23), and a separate bot run with kids' and adults' chat circles passed 22 of 22. It covers challenges and refusals, a full match through to a winner, getting home with the same items and game mode, quitting mid-match, and a crash with players in the arena. Bots can't click a dialog or crouch where the server sees it, so the console answers for them and a test-only tag stands in for crouching. Nobody has played a match in a real game client yet, so the dialog, the standoff and how a fight looks are untested, and so is Paper 26.2 and 26.3 with real players.

## What it does

- **Challenging:** crouch and right-click another player while one of your Mobbits is out. They get a dialog: "Sam wants to throw down! Are you ready to tussle, cowboy?" with **Hold my bread!** and **Rain check.** Nothing starts without their yes, and you see their answer in a short pop-up. There are no commands for players, and nothing happens from chat or from standing close.
- **Who can be challenged:** only players Posse lets you talk to, both ways. Without Posse, challenges stay off unless `require-posse` is set to false. After a rain check, or a challenge left unanswered or closed, the same challenge waits a minute.
- **The arena:** a hidden world nobody can walk or teleport into. Each match gets its own room, 256 blocks from the next, from a design an admin saved with a structure block, or a plain fenced ring if there are none. A pair often gets the same design, and it changes every few days. The room is cleared after.
- **Matches at once:** up to 64 run side by side, each in its own room, and none can see, hear or reach another. Players stay in their own room: anyone who strays or falls out is put back on their watching spot. When all 64 rooms are busy, the next challenge accepted is turned away with "Every arena room is in use. Try again in a bit." Nobody is in two matches.
- **Getting there and back:** a short fade. Where you stood, which way you faced and your game mode are saved to disk first, so a disconnect or a crash still sends you home on your next join. A server stop or restart mid-match sends everyone home first. If your spot became unsafe, you land on the nearest safe block. Health and hunger don't change in the arena: nobody is hurt, heals or gets hungry there.
- **Your things:** the arena is adventure mode with no drops, pickups, breaking, placing or item use, so you come back with exactly what you had. Your Mobbits out in the world go home to your Wayhaven before you leave.
- **The match:** pick up to 5 Mobbits in the room's Wayhaven menu, in the order they'll fight. If time runs out, your strongest are picked. Then the standoff: both first Mobbits line up facing each other, the bell rings and a countdown runs while nobody moves. One Mobbit each fights at a time; when one is tuckered out the next jumps in, and the first side to run out loses. The allay never fights, so it can't be picked.
- **Nothing is wagered or lost:** the Mobbits in the ring are stand-ins MobbitMoshpit spawns, and their health is the match's own. Every Mobbit is at full health afterward, and nothing about a real Mobbit changes. Players never take damage.
- **Even levels:** `even-level` puts every Mobbit at one level for the match, so fresh Mobbits fight on equal terms.
- **Music:** sounds from your own resource pack, played only to the two players: an intro when they arrive, a battle loop, and a win or lose sting. It never replaces a vanilla sound. With none set, it's silent apart from the bell.

## Works with

**Requires**

Mobbits.

**Works with**

None of these are needed for MobbitMoshpit to work.

- **Posse**: decides who may challenge whom. Without it, challenges stay off unless the config says otherwise.

**Required by**

Nothing requires it.

## Install or build

Needs Paper 26.1 or newer, Java 25, and Mobbits 0.14.0 or newer. Posse is optional but recommended (see `require-posse`).

```
./gradlew build    # build/libs/MobbitMoshpit-<version>.jar
```

Put the jar in `plugins/` next to Mobbits' and start the server. The arena world, `mobbitmoshpit_arena`, is made on first start. To add a room design, build it anywhere, save it with a structure block named `mobbitmoshpit:<name>` (up to 33 by 30 by 33 blocks), and keep open floor along its middle on the east-west line, one block above its bottom layer: Mobbits stand 5 blocks either side of the center and players watch from 9.


### Upgrading from 0.2.x (the rename)

0.3.0 is MobShowdown renamed, and it needs Mobbits 0.14.0, MobSquad's new name, so swap both jars in the same stop and follow the Mobbits checklist too. No old name is kept as an alias. With the server stopped and a fresh backup:

1. Rename the folder `plugins/MobShowdown` to `plugins/MobbitMoshpit`. It holds `config.yml` and the saved return spots in `origins`, so a player who was mid-match still gets home.
2. Rename the arena world folder `mobshowdown_arena` to `mobbitmoshpit_arena`, and change `arena-world: mobshowdown_arena` to `arena-world: mobbitmoshpit_arena` in `plugins/MobbitMoshpit/config.yml`. If a world manager such as Multiverse lists the arena world, rename it there too.
3. Room designs: rename the folder `<main world>/generated/mobshowdown` to `<main world>/generated/mobbitmoshpit`, and use `mobbitmoshpit:<name>` in structure blocks from now on.
4. In your permissions plugin, rename `mobshowdown.challenge` to `mobbitmoshpit.challenge` and `mobshowdown.admin` to `mobbitmoshpit.admin`.
5. Anything that runs the command changes `/mobshowdown` to `/mobbitmoshpit`.
6. Replace `MobShowdown-*.jar` with `MobbitMoshpit-0.3.0.jar` (and `MobSquad-*.jar` with `Mobbits-0.14.0.jar`), start, and check the console.

## Commands

| Command | Who | What |
| --- | --- | --- |
| `/mobbitmoshpit` | everyone | How to challenge someone |
| `/mobbitmoshpit status` | `mobbitmoshpit.admin` | Matches running, challenges waiting, saved designs |
| `/mobbitmoshpit end <player>` | `mobbitmoshpit.admin` | Ends that player's match and sends both home |
| `/mobbitmoshpit reload` | `mobbitmoshpit.admin` | Reads config.yml again (the arena world and `require-posse` change after a restart) |
| `/mobbitmoshpit answer <player> yes\|no` | console only | Answers a challenge in a player's place, for automated tests |

`mobbitmoshpit.challenge` (default true) lets a player challenge and be challenged.

## Tests

`./gradlew test` runs the unit tests: the challenge rules, picks, design choice, match sides and config.

`test/suite.mjs` runs the bot tests on one throwaway Paper server on 127.0.0.1, with bots joining through ViaVersion. It needs Node, `npm install` in `test/`, and:

```
MMP_TEST_WORK=/empty/folder MMP_TEST_JARS=/folder/with/jars MMP_TEST_PORT=<free port> MMP_TEST_JAVA=/path/to/java25 node test/suite.mjs
```

`MMP_TEST_JARS` holds `paper-26.1.2.jar`, `ViaVersion-5.12.2.jar` and `ViaBackwards-5.12.2.jar` (`MMP_TEST_PAPER` picks another Paper jar). It runs on 26.1.2 because Paper 26.3 kicks the 1.21.11 bots when they move, and a bot that can't move can't open a menu. The server starts with `-Dmobbitmoshpit.test.sneak-tag=true`, which makes the scoreboard tag `mobbitmoshpit-test-sneak` count as crouching. Without that flag the tag does nothing. Mobbits and Posse come from their own builds next to this repo. `MMP_TEST_EXTRA` adds more plugin jars, comma-separated: on 2026-11-16 the suite passed 42/42 on 26.1.2 with Multiverse-Core 5.8.2 and Multiverse-Inventories 5.3.6 added, so a match returns inventories unchanged when Multiverse-Inventories swaps them between worlds.

## Not affiliated

MobbitMoshpit isn't affiliated with or endorsed by the makers of any creature-collecting game.

## License

GPL 3.0 only (GPL-3.0-only). Copyright (C) 2026 EXTANT APE. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Releases before this change were MIT and stay MIT.

### What this means for you

A plain summary, not the license itself. The LICENSE file is what counts.

- **Players and server owners:** use it for anything, free, including on a public or paid server. Running it for other people doesn't mean you have to share anything.
- **If you change it for yourself:** go ahead. Changes you keep to yourself stay yours.
- **If you share or sell a copy, changed or not:** give everyone who gets it the full source code under GPL 3.0, and keep the copyright and license notices.
- **If you build it into your own plugin and share that:** your whole plugin has to be GPL 3.0 too.
- **Businesses:** you can use it freely, but you can't ship a closed version.
