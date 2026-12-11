# Test audit

## 2026-12-11 (K1181, matches at once and getting home)
- Promises: every match gets its own room, 256 blocks apart, and matches at once never touch each other; a full arena refuses the next match clearly; a freed room is reused; nobody is in two matches; players come home to the same block, game mode, items, health and food after every way a match can end (win, forfeit, leaving the server, an admin ending it, a server stop, a crash); a failed start leaves no return spot behind.
- Covered: unit `RoomsTest` (64 distinct rooms, the 65th refused, a freed room reused, rooms never overlap, watch spots inside the room and the void outside), `SeatsTest` (two pairs at once, nobody in two matches, nobody against themselves, a late call from an old match can't unseat a player), `OriginsTest` (exact round trip, survives a restart, no half-written file, both spots or neither, an earlier spot put back). Bot suite section "two moshpits at once": two matches in different rooms, a command teleport into the other room refused, a stray put back, `/kill` in the arena does nothing, ending one match leaves the other running and silent, the freed room reused, and items, health and food unchanged. Section "a server stop mid-match": with two matches running, a stop sends all four home before saving, so no return spot is left and they join on their own blocks.
- Gaps skipped (and why): 65 matches at once with bots (the refusal is the same `claim()` the unit test fills; 130 bots is overkill); a plugin disable on its own (it's the same `endAll` a server stop runs, which the bot suite covers); a teleport that another plugin refuses on the way in (no plugin in the test server refuses one; the call-off path is covered by reading).

## 2026-12-04 (0.3.0, the rename to MobbitMoshpit, D461, D463)
- Promises: no old name in code, resources, paths, commands, permissions or the API stub (D194); the plugin is MobbitMoshpit, requires Mobbits and has exactly the two new permissions; it works with the renamed Mobbits 0.14.0.
- Covered: unit `NamesTest` (every file and path under `src/main` and `stub`, and the plugin file's name, main class, Mobbits dependency and permissions); the bot suite run against the Mobbits 0.14.0 jar from the same pass, which drives `/mobbits` and the new API end to end.
- Gaps skipped (and why): moving an existing arena world and saved designs to the new names is file renames done by the admin, checked in the install rehearsal on a server copy rather than here.

## 2026-11-25 (0.2.0, Posse rename)
- Promises: challenges stay off without Posse (`require-posse` true by default); the old `require-mayor` key is not read; reach stays Posse's chat reach.
- Covered: `SettingsTest` (default true, the new key works, the old key is ignored and still gives true), `RulesTest` (refusal without Posse, same answer for every refusal), and the bot suite's Posse section with the real Posse 0.11.0 jar (46/46 on Paper 26.1.2).
- Gaps skipped (and why): a bot run with no Posse jar at all. The refusal is the same code path as `require-posse` true with no reach service, which `RulesTest` covers; the hook only loads when the plugin `Posse` is enabled.

## 2026-11-23 (0.1.2, after the no-answer cooldown fix)
- Promises: a challenge left unanswered or closed with Escape starts the same per-pair cooldown as a rain check (D270); reach stays Posse's chat reach.
- Covered: the no-answer cooldown by the bot suite's "no answer counts as a no" section (the challenge times out, then the same challenge is refused with the new wording); rain check, Posse reach and fail-closed cases unchanged (RulesTest, bot suite).
- Gaps added: the no-answer section above. The suite now runs against MobSquad 0.9.0 and the earlier Posse 0.7.0, the version on the live server.
- Gaps skipped (and why): Escape itself, because bots can't open or close a dialog; Escape leaves the challenge pending until it times out, so the timeout case covers it. A real-client look at the dialog stays on the tester plan.

## 2026-11-16 (0.1.0, first audit)

What the plugin promises, from the README, the decisions and the brief, and what proves each one.

**Covered**
- Challenges need a critter out, aren't sent to yourself, follow Posse both ways, and fail closed without Posse: `RulesTest` (every refusal, the same answer whatever the reason) and the bot suite (no critter out, a Posse circle-only world).
- Nothing starts without the target's yes; a rain check ends it and starts the cooldown; one challenge at a time: bot suite.
- Nothing is said in chat: bot suite.
- Both reach the arena with their own critters sent home first, in adventure mode: bot suite.
- Picks fill in when time runs out with the strongest fighters; the allay never fights: `RulesTest.theStrongestFightersArePickedWhenTimeRunsOut`, bot suite.
- Standoff, countdown, a fight with real hits, a winner, the next critter jumping in at full health: `SideTest`, bot suite (the winner line in the log, no stand-in vanished).
- Back on the same block, with exactly the items and game mode they left with, no damage taken, the room cleared, no origin left: bot suite.
- Nobody teleports into the arena: bot suite.
- Quitting mid-match forfeits and the other goes home; the one who quit goes home on joining: bot suite.
- A crash mid-match: both go home on joining, game mode back, nobody hurt on the way: bot suite.
- Config: safe defaults (require-posse true), out-of-range values fall back and are reported, vanilla sounds refused, even-level: `SettingsTest`.
- Design choice is the same whoever challenges and rotates every three days: `RulesTest`.

**Gaps added in this pass**
- The crash case that stranded a player in the empty room, now fixed and checked ("nobody died on the way back").
- "With a winner": the match must end through hits, not through the vanished stand-in safety net.

**Gaps skipped, with why**
- The dialog's look and buttons, the bell, titles, music and particles: needs a real client (batched for a play test).
- Saved arena designs from structure files: no design in the test world yet; the plain ring is covered. Worth a bot test once a design exists.
- Multiverse-Inventories and other world plugins: not on the test server. The arena keeps inventories untouched and the bot suite checks items, so the risk is a world plugin acting on the teleport. Check on a clone of the real server before going live.
- Paper 26.2 and 26.3: the bots can't open menus on 26.3 (ViaVersion kicks moving 1.21.11 bots), so the suite runs on 26.1.2.
- `/mobshowdown end` and `/mobshowdown reload` beyond the reload the suite uses: small admin paths; covered by reading.

## 2026-11-16: cleanup (D226)

- **Covered:** the harness records each server folder it creates and each Java process it starts. When the run ends (pass, fail, an uncaught error, Ctrl-C, SIGTERM or SIGHUP) it kills those processes and deletes those folders, and nothing else. A folder from an earlier run that's in the way stops the run; it isn't deleted. `KEEP_TEST_SERVERS=1` keeps the folders for debugging.
- **Checked by hand:** on MobShowdown, a full run (42/42) and a run interrupted after 45 seconds both left the work folder empty, with no Java left and the test port closed. The other harnesses use the same code.
- **Gap skipped:** the suite can't check its own leftovers, because cleanup runs as the process exits. A wrapper that checks after the suite exits would add more machinery than the check is worth here.
