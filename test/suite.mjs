// MobbitMoshpit's bot tests, on one throwaway Paper server with Mobbits and Posse. Everything is made up: the world,
// the players and their mobbits. Bots can't click a dialog, so the console answers challenges for them
// (/mobbitmoshpit answer, console only). Run: node test/suite.mjs   (see README "Tests" for the environment)
import { readFileSync, existsSync, readdirSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { Vec3 } from 'vec3'
import { JARS, WORK, freshServer, Server, bot, quit, inv, sleep, until, check, section, summary, jar } from './harness.mjs'

const PAPER = process.env.MMP_TEST_PAPER ?? 'paper-26.1.2.jar'
const physics = !/26\.3/.test(PAPER) // 26.3 behind ViaVersion kicks bots that move; there they stand where /tp puts them
// MMP_TEST_<REPO>_JAR (MMP_TEST_POSSE_JAR, MMP_TEST_MOBBITS_JAR) names a jar to use instead of the repo's build/libs.
const sibling = (repo, re) => { const o = process.env['MMP_TEST_' + repo.toUpperCase() + '_JAR']; if (o) return o; const d = path.join(process.env.HOME, 'Code/ExtantApe', repo, 'build/libs'); const f = readdirSync(d).filter(n => re.test(n)).sort(); if (!f.length) throw new Error('no ' + repo + ' jar in ' + d); return path.join(d, f.at(-1)) }
const plugins = [jar('ViaVersion-5.12.2.jar'), jar('ViaBackwards-5.12.2.jar'), sibling('Mobbits', /^Mobbits-[\d.]+\.jar$/), sibling('Posse', /^Posse-[\d.]+\.jar$/)]
// MMP_TEST_EXTRA: more plugin jars, comma-separated, such as Multiverse-Core and Multiverse-Inventories, to check that
// a match still returns inventories unchanged when another plugin swaps them between worlds.
for (const extra of (process.env.MMP_TEST_EXTRA ?? '').split(',').filter(Boolean)) plugins.push(extra)
// MMP_TEST_LM=<LevelledMobs jar> adds LevelledMobs with its default rules, which level every mob, and checks the fighters
// are left alone (no level, so no extra health or second nametag).
const LM = process.env.MMP_TEST_LM
if (LM) plugins.push(LM)

// easy, not peaceful: peaceful removes hostile mobs, and the skeleton is a mobbit here (no monsters spawn either way)
const dir = freshServer('moshpit', { paper: jar(PAPER), plugins, props: { difficulty: 'easy' } })
const cfgDir = path.join(dir, 'plugins/MobbitMoshpit')
const { mkdirSync } = await import('node:fs'); mkdirSync(cfgDir, { recursive: true })
writeFileSync(path.join(cfgDir, 'config.yml'), readFileSync(new URL('../src/main/resources/config.yml', import.meta.url), 'utf8')
  .replace('pick-seconds: 30', 'pick-seconds: 6').replace('answer-seconds: 30', 'answer-seconds: 20').replace('countdown-seconds: 3', 'countdown-seconds: 2')
  .replace('rain-check-cooldown-seconds: 60', 'rain-check-cooldown-seconds: 30'))
const s = new Server({ dir, jvm: ['-Dmobbitmoshpit.test.sneak-tag=true'] }) // a tagged player counts as crouching; see Challenges.crouching
let failed = 1
const X = 0, Y = -60, Z = 0
const inArena = async name => (await s.ask(`execute as ${name} at @s if dimension minecraft:mobbitmoshpit_arena`, 400)).join(' ').includes('passed')
const status = async () => (await s.ask('mobbitmoshpit status', 500)).join(' | ')
const at = b => b.entity.position.clone()
// Wild slimes still spawn in the flat test world on Easy and hit the bots (seen 2026-11-23), so clear them each time.
async function place(b, name, x, z, yaw = 0, pitch = 0) { await s.ask('kill @e[type=minecraft:slime]', 300); await s.ask(`tp ${name} ${x + 0.5} ${Y} ${z + 0.5} ${yaw} ${pitch}`, 600); await until(() => b.entity.position.distanceTo(new Vec3(x + 0.5, Y, z + 0.5)) < 1.5, 5000) }
async function openWayhaven(b, pos) { const opened = new Promise((ok, fail) => { b.once('windowOpen', ok); setTimeout(() => fail(new Error('no menu')), 6000) }); await b.activateBlock(b.blockAt(pos)); return opened }
function bars(b) { if (!b.bars) { b.bars = []; b.on('actionBar', m => b.bars.push(m.toString())) } return b.bars }
async function crouchClick(b, target) { bars(b); await s.ask(`tag ${b.username} add mobbitmoshpit-test-sneak`, 200); { const e = b.players[target].entity; await b.activateEntityAt(e, e.position.offset(0, 1, 0)) }; await sleep(400); await s.ask(`tag ${b.username} remove mobbitmoshpit-test-sneak`, 200) }
const waiting = async () => +((await status()).match(/challenges waiting: (\d+)/)?.[1] ?? -1)
const matchesNow = async () => +((await status()).match(/Matches: (\d+)/)?.[1] ?? -1)

try {
  await s.start()
  check('MobbitMoshpit starts and finds Mobbits', s.all.some(l => /Arena world mobbitmoshpit_arena is ready/.test(l)), s.all.filter(l => /MobbitMoshpit/.test(l)).slice(-5).join(' | '))
  check('challenges follow Posse', s.all.some(l => /Challenges follow Posse's chat rules/.test(l)))
  const sam = await bot('Sam', { physics }), pat = await bot('Pat', { physics })
  await s.ask('op Sam', 300)
  for (const [who, c, lvl] of [['Sam', 'fox', 20], ['Sam', 'chicken', 5], ['Sam', 'allay', 30], ['Pat', 'skeleton', 15], ['Pat', 'bee', 8]]) {
    await s.ask(`mobbits give ${who} ${c}`, 300); await s.ask(`mobbits level ${who} ${c} ${lvl}`, 300)
  }
  await s.ask('mobbits xp Sam 1000000', 300); await s.ask('mobbits xp Pat 1000000', 300)
  await s.ask('gamemode survival Sam', 200); await s.ask('gamemode survival Pat', 200)
  await s.ask('item replace entity Sam hotbar.5 with minecraft:bread 7', 200); await s.ask('item replace entity Sam inventory.3 with minecraft:iron_sword 1', 200)
  const vault = new Vec3(X, Y, Z + 3)
  await s.ask(`setblock ${vault.x} ${vault.y} ${vault.z} minecraft:vault`, 300)
  /** Sends a mobbit out from the Wayhaven, unless one of that kind is already beside the player (a click would call it back). */
  async function sendOut(b, name, kind) {
    if ((await s.ask(`execute as ${name} at @s if entity @e[type=${kind},distance=..10]`, 400)).join(' ').includes('passed')) return true
    await place(b, name, X, Z, 0, 20)
    const w = await openWayhaven(b, vault); await sleep(500)
    const i = w.slots.findIndex(x => x?.name === kind + '_spawn_egg')
    const from = b.chatLog.length
    if (i >= 0) await b.clickWindow(i, 0, 0)
    await sleep(800); b.closeWindow(w); await sleep(300)
    const ok = (await s.ask(`execute as ${name} at @s if entity @e[type=${kind},distance=..10]`, 400)).join(' ').includes('passed')
    if (!ok) console.log(`    (${name} ${kind}: slot ${i}, menu ${w.slots.slice(0, 9).map(x => x?.name).join(',')}, said ${b.chatLog.slice(from).join(' | ')})`)
    return ok
  }
  await place(sam, 'Sam', X, Z, 0, 20); await sleep(500)
  let from = sam.chatLog.length
  sam.chat('/mobbits wayhaven add'); await sleep(1000)
  check('an admin marks the vault as a Wayhaven', sam.chatLog.slice(from).some(m => /Wayhaven/.test(m)), sam.chatLog.slice(from).join(' | '))
  await place(pat, 'Pat', X + 2, Z, 90)

  if (!physics) {
    // a challenge needs a Mobbit out, and only the Wayhaven menu sends one out, which bots can't open on 26.3
    console.log("\n# challenges and matches: skipped on 26.3, where the bots can't use a block")
    check('no MobbitMoshpit or Mobbits errors', s.exceptions().length === 0, s.exceptions().slice(0, 5).join(' | '))
    await quit(sam); await quit(pat)
    failed = summary()
    await s.stop().catch(() => {})
    process.exit(failed ? 1 : 0)
  }

  section('challenges')
  await crouchClick(sam, 'Pat')
  check('crouch-clicking with no mobbit out does nothing', await waiting() === 0)
  check('Sam has a fox out', await sendOut(sam, 'Sam', 'fox'))
  await place(sam, 'Sam', X, Z, -90); await place(pat, 'Pat', X + 2, Z, 90)
  await crouchClick(sam, 'Pat')
  check('a crouch-click with a mobbit out sends a challenge', await waiting() === 1, (await status()) + ' / bar: ' + bars(sam).slice(-3).join(' | ') + ' / entity ' + !!sam.players.Pat?.entity)
  await crouchClick(sam, 'Pat')
  check('a second challenge while one is waiting is refused', await waiting() === 1)
  let out = (await s.ask('mobbitmoshpit answer Pat no', 500)).join(' ')
  check('a rain check ends it', /Answered no/.test(out) && await waiting() === 0, out)
  await sleep(500)
  await crouchClick(sam, 'Pat')
  check('the same challenge right after a rain check waits its turn', await waiting() === 0)
  check('nothing was said in chat about it', !pat.chatLog.some(m => /Sam/.test(m)), pat.chatLog.join(' | '))

  section('a match, there and back')
  await s.ask('mobbitmoshpit reload', 300)
  // a fresh pair has no cooldown: Pat challenges Sam
  check('Pat has a skeleton out', await sendOut(pat, 'Pat', 'skeleton'))
  await place(sam, 'Sam', X, Z, -90); await place(pat, 'Pat', X + 2, Z, 90)
  const samFrom = at(sam), patFrom = at(pat), samInv = JSON.stringify(inv(sam))
  await crouchClick(pat, 'Sam')
  check('Pat challenges Sam', await waiting() === 1, await status())
  out = (await s.ask('mobbitmoshpit answer Sam yes', 500)).join(' ')
  check('Hold my bread starts a match', /Answered yes/.test(out), out)
  check('both arrive in the hidden arena', await until(async () => await inArena('Sam') && await inArena('Pat'), 10000))
  check('their mobbits went home first', !(await s.ask('execute as Sam at @s if entity @e[type=fox,distance=..20]', 400)).join(' ').includes('passed'))
  check('both are in adventure mode there', (await s.ask('execute as Sam if entity @s[gamemode=adventure]', 300)).join(' ').includes('passed'))
  check('a match is picking', /picking/.test(await status()), await status())
  check('the standoff starts once picks are in (time ran out, so the strongest were picked)', await until(async () => /standoff|fighting/.test(await status()), 15000), await status())
  check('the fight starts after the countdown', await until(async () => /fighting/.test(await status()), 10000), await status())
  check('stand-ins are in the ring', (await s.ask('execute in minecraft:mobbitmoshpit_arena if entity @e[type=!player,distance=0..]', 400)).join(' ').includes('passed'))
  if (LM) {
    const fighter = 'execute in minecraft:mobbitmoshpit_arena run data get entity @e[type=!player,limit=1,sort=random,distance=0..] BukkitValues'
    await sleep(7000) // longer than LevelledMobs' 6-second recheck, so a late levelling would show
    const pdc = (await s.ask(fighter, 400)).join(' ')
    check('LevelledMobs: a fighter carries the opt-out key', pdc.includes('levelledmobs:nolevel'), pdc)
    check('LevelledMobs: and was given no level', pdc.includes('mobbitmoshpit:fighter') && !pdc.includes('levelledmobs:level'), pdc)
  }
  check('the match ends', await until(async () => await matchesNow() === 0, 240000, 1000), await status())
  check('with a winner, after real hits (no stand-in vanished)', !s.log.some(l => /kept vanishing/.test(l)) && s.log.some(l => /Moshpit in room \d+: (Sam|Pat) won against (Sam|Pat)/.test(l)),
    s.log.filter(l => /Moshpit/.test(l)).join(' | '))
  check('both are home', await until(async () => !(await inArena('Sam')) && !(await inArena('Pat')), 10000))
  await sleep(1500)
  check('Sam is back on the same block', at(sam).distanceTo(samFrom) < 1.2, `${at(sam)} vs ${samFrom}`)
  check('Pat is back on the same block', at(pat).distanceTo(patFrom) < 1.2, `${at(pat)} vs ${patFrom}`)
  check('Sam has exactly the items he left with', JSON.stringify(inv(sam)) === samInv, JSON.stringify(inv(sam)) + ' vs ' + samInv)
  check('survival mode is back', (await s.ask('execute as Sam if entity @s[gamemode=survival]', 300)).join(' ').includes('passed'))
  check('no player took damage', sam.hurt === 0 && pat.hurt === 0, `${sam.hurt} ${pat.hurt}`)
  check('the ring is empty again', !(await s.ask('execute in minecraft:mobbitmoshpit_arena if entity @e[type=!player,distance=0..]', 400)).join(' ').includes('passed'))
  check('no origin files are left', readdirSync(path.join(dir, 'plugins/MobbitMoshpit/origins')).filter(f => f.endsWith('.yml')).length === 0)

  section('the arena is closed to everyone else')
  await s.ask('execute in minecraft:mobbitmoshpit_arena run tp Pat 0.5 65 0.5', 600)
  check('a teleport into the arena by command is refused', !(await inArena('Pat')))

  section('leaving mid-match')
  await s.ask('mobbitmoshpit reload', 200)
  await place(sam, 'Sam', X, Z, -90); await place(pat, 'Pat', X + 2, Z, 90)
  await sendOut(sam, 'Sam', 'fox'); await place(sam, 'Sam', X, Z, -90); await place(pat, 'Pat', X + 2, Z, 90)
  const patHome = at(pat)
  await crouchClick(sam, 'Pat'); await sleep(300)
  // Sam's cooldown on Pat is over by now? It's 30 s in this test config; wait it out if needed.
  if (await waiting() === 0) { await sleep(25000); await crouchClick(sam, 'Pat') }
  await s.ask('mobbitmoshpit answer Pat yes', 500)
  check('a second match starts', await until(async () => await inArena('Pat'), 10000))
  await quit(pat)
  check('the one who left loses, and the other goes home', await until(async () => await matchesNow() === 0 && !(await inArena('Sam')), 15000), await status())
  check('the one who left still has an origin saved', existsSync(path.join(dir, 'plugins/MobbitMoshpit/origins')) && readdirSync(path.join(dir, 'plugins/MobbitMoshpit/origins')).length === 1)
  const pat2 = await bot('Pat', { physics })
  check('back after leaving, they go home on joining', await until(async () => !(await inArena('Pat')), 8000) && pat2.entity.position.distanceTo(patHome) < 1.5, `${pat2.entity.position}`)

  section('crash recovery')
  await place(sam, 'Sam', X, Z, -90); await place(pat2, 'Pat', X + 2, Z, 90)
  await sleep(31000)
  await sendOut(sam, 'Sam', 'fox'); await place(sam, 'Sam', X, Z, -90); await place(pat2, 'Pat', X + 2, Z, 90)
  await crouchClick(sam, 'Pat'); await s.ask('mobbitmoshpit answer Pat yes', 500)
  check('a third match starts', await until(async () => await inArena('Sam') && await inArena('Pat'), 10000))
  await quit(sam); await quit(pat2)
  await s.kill9()
  await s.start()
  const sam3 = await bot('Sam', { physics }), pat3 = await bot('Pat', { physics })
  check('after a crash, both go home on joining', await until(async () => !(await inArena('Sam')) && !(await inArena('Pat')), 10000))
  check('nobody died on the way back', !s.log.some(l => /(Sam|Pat) (fell|died|was )/.test(l)), s.log.filter(l => /(Sam|Pat) (fell|died|was )/.test(l)).join(' | '))
  check('and their game mode is back', (await s.ask('execute as Sam if entity @s[gamemode=survival]', 300)).join(' ').includes('passed'))

  section('Posse decides who can be challenged')
  // kill -9 may have lost the vault block the world hadn't saved yet; put it back (Mobbits keeps the Wayhaven mark)
  await s.ask(`setblock ${vault.x} ${vault.y} ${vault.z} minecraft:vault`, 300)
  await place(sam3, 'Sam', X, Z, 0, 20); sam3.chat('/mobbits wayhaven add'); await sleep(800)
  const posseCfg = path.join(dir, 'plugins/Posse/config.yml')
  writeFileSync(posseCfg, readFileSync(posseCfg, 'utf8').replace('circles: []', 'circles: [family]').replace('circle-only-worlds: []', 'circle-only-worlds: [testworld]'))
  await s.ask('posse reload', 800)
  await place(sam3, 'Sam', X, Z, -90); await place(pat3, 'Pat', X + 2, Z, 90)
  check('Sam has a fox out again', await sendOut(sam3, 'Sam', 'fox'))
  await place(sam3, 'Sam', X, Z, -90)
  await crouchClick(sam3, 'Pat')
  check('a player Posse keeps you from talking to can\'t be challenged', await waiting() === 0, await status())

  section('no answer counts as a no')
  writeFileSync(posseCfg, readFileSync(posseCfg, 'utf8').replace('circles: [family]', 'circles: []').replace('circle-only-worlds: [testworld]', 'circle-only-worlds: []'))
  await s.ask('posse reload', 800)
  await place(sam3, 'Sam', X, Z, -90); await place(pat3, 'Pat', X + 2, Z, 90)
  await crouchClick(sam3, 'Pat')
  check('with Posse back to open, the challenge goes out', await waiting() === 1, await status())
  check('left unanswered, it ends when time runs out', await until(async () => await waiting() === 0, 25000, 1000), await status())
  await place(sam3, 'Sam', X, Z, -90); await place(pat3, 'Pat', X + 2, Z, 90)
  await crouchClick(sam3, 'Pat'); await sleep(500)
  check('the same challenge right after no answer waits its turn', await waiting() === 0, await status())
  // The bots don't receive action bars here, so prove it was the cooldown by its timing: once it's over (30 s in
  // this test config), the same challenge goes out again.
  await sleep(31000)
  await place(sam3, 'Sam', X, Z, -90); await place(pat3, 'Pat', X + 2, Z, 90)
  await crouchClick(sam3, 'Pat')
  check('and goes out again once the cooldown is over', await waiting() === 1, await status())
  await s.ask('mobbitmoshpit answer Pat no', 500)

  section('two moshpits at once')
  // Picking runs long here, so both matches are still going while they're checked (the bots never pick).
  writeFileSync(path.join(cfgDir, 'config.yml'), readFileSync(path.join(cfgDir, 'config.yml'), 'utf8').replace('pick-seconds: 6', 'pick-seconds: 90'))
  await s.ask('mobbitmoshpit reload', 300)
  const lee = await bot('Lee', { physics }), kim = await bot('Kim', { physics })
  for (const [who, c, lvl] of [['Lee', 'fox', 12], ['Kim', 'chicken', 10]]) { await s.ask(`mobbits give ${who} ${c}`, 300); await s.ask(`mobbits level ${who} ${c} ${lvl}`, 300) }
  await s.ask('gamemode survival Lee', 200); await s.ask('gamemode survival Kim', 200)
  await s.ask('item replace entity Kim hotbar.2 with minecraft:apple 3', 200)
  const xOf = async name => +((await s.ask(`data get entity ${name} Pos`, 400)).join(' ').match(/data: \[(-?[\d.]+)d/)?.[1] ?? NaN)
  const roomsNow = async () => Object.fromEntries([...(await status()).matchAll(/room (\d+): (\w+) vs (\w+)/g)].flatMap(m => [[m[2], +m[1]], [m[3], +m[1]]]))
  const originsLeft = () => readdirSync(path.join(dir, 'plugins/MobbitMoshpit/origins')).filter(f => f.endsWith('.yml')).length
  check('Pat has a skeleton out', await sendOut(pat3, 'Pat', 'skeleton'))
  check('Sam has a fox out', await sendOut(sam3, 'Sam', 'fox'))
  await place(sam3, 'Sam', X, Z, -90); await place(lee, 'Lee', X + 2, Z, 90)
  await place(pat3, 'Pat', X, Z + 6, -90); await place(kim, 'Kim', X + 2, Z + 6, 90)
  const team = { Sam: sam3, Lee: lee, Pat: pat3, Kim: kim }
  const home = {}
  for (const [n, b] of Object.entries(team)) home[n] = { at: at(b), inv: JSON.stringify(inv(b)), health: b.health, food: b.food }
  await crouchClick(sam3, 'Lee'); await crouchClick(pat3, 'Kim')
  check('two challenges go out, one per pair', await waiting() === 2, await status())
  await s.ask('mobbitmoshpit answer Lee yes', 500); await s.ask('mobbitmoshpit answer Kim yes', 500)
  check('all four arrive in the arena', await until(async () => { for (const n of Object.keys(team)) if (!(await inArena(n))) return false; return true }, 12000))
  let rooms = await roomsNow()
  check('two matches run at once, each pair in its own room', await matchesNow() === 2 && rooms.Sam === rooms.Lee && rooms.Pat === rooms.Kim && rooms.Sam !== rooms.Pat, await status())
  const samX = await xOf('Sam'), kimX = await xOf('Kim')
  check('the two rooms are 256 blocks apart', Math.abs(Math.abs(samX - kimX) - 256 * Math.abs(rooms.Sam - rooms.Pat)) < 20, `${samX} ${kimX}`)
  await s.ask(`execute in minecraft:mobbitmoshpit_arena run tp Kim ${samX} 65 0.5`, 800); await sleep(800)
  check("a player can't be moved into the other match's room", Math.abs((await xOf('Kim')) - samX) > 200 && await inArena('Kim'), `${await xOf('Kim')} vs ${samX}`)
  await s.ask(`execute in minecraft:mobbitmoshpit_arena run tp Kim ${kimX + 60} 65 0.5`, 800); await sleep(1200)
  check('a player who strays out of their room goes back to it', Math.abs((await xOf('Kim')) - kimX) < 20, `${await xOf('Kim')} vs ${kimX}`)
  await s.ask('kill Kim', 600); await sleep(800)
  check('a /kill in the arena does nothing, and the match carries on', await inArena('Kim') && await matchesNow() === 2 && kim.health > 0, `${kim.health} ${await status()}`)
  const fromPat = pat3.chatLog.length, fromKim = kim.chatLog.length
  await s.ask('mobbitmoshpit end Sam', 600)
  check('ending one match sends only that pair home', await until(async () => !(await inArena('Sam')) && !(await inArena('Lee')), 8000) && await inArena('Pat') && await inArena('Kim'))
  check('the other match carries on, still picking', await matchesNow() === 1 && /Pat vs Kim, picking/.test(await status()), await status())
  check('and its players heard nothing about it', pat3.chatLog.slice(fromPat).concat(kim.chatLog.slice(fromKim)).every(m => !/Sam|Lee/.test(m)), pat3.chatLog.slice(fromPat).concat(kim.chatLog.slice(fromKim)).join(' | '))
  await sleep(1500)
  for (const n of ['Sam', 'Lee']) {
    const b = team[n]
    check(`${n} is back on the same block, with the same things, health and food`, at(b).distanceTo(home[n].at) < 1.2 && JSON.stringify(inv(b)) === home[n].inv && b.health === home[n].health && b.food === home[n].food,
      `${at(b)} vs ${home[n].at}, ${JSON.stringify(inv(b))} vs ${home[n].inv}, ${b.health}/${b.food} vs ${home[n].health}/${home[n].food}`)
  }
  const oldRoom = rooms.Sam
  check('Sam has a fox out again', await sendOut(sam3, 'Sam', 'fox'))
  await place(sam3, 'Sam', X, Z, -90); await place(lee, 'Lee', X + 2, Z, 90)
  home.Sam.at = at(sam3); home.Lee.at = at(lee)
  await crouchClick(sam3, 'Lee'); await s.ask('mobbitmoshpit answer Lee yes', 500)
  check('a new match starts while the other runs', await until(async () => await inArena('Sam') && await inArena('Lee'), 12000) && await matchesNow() === 2, await status())
  rooms = await roomsNow()
  check('and reuses the room that was freed', rooms.Sam === oldRoom && rooms.Pat !== oldRoom, await status())

  section('a server stop mid-match')
  check('four return spots are saved on disk', originsLeft() === 4, originsLeft())
  await s.stop()
  check('stopping the server sent everyone home first (no return spots left)', originsLeft() === 0, originsLeft())
  check('nobody was left in the arena in the saved player data', !s.log.some(l => /Couldn't send .* home/.test(l)), s.log.filter(l => /home/.test(l)).join(' | '))
  await s.start()
  const back = {}
  for (const n of Object.keys(team)) back[n] = await bot(n, { physics })
  check('after the restart, nobody is in the arena', await until(async () => { for (const n of Object.keys(back)) if (await inArena(n)) return false; return true }, 8000))
  await sleep(1500)
  for (const n of Object.keys(back)) {
    const b = back[n]
    check(`${n} is on the same block, with the same things, health and food`, at(b).distanceTo(home[n].at) < 1.2 && JSON.stringify(inv(b)) === home[n].inv && b.health === home[n].health && b.food === home[n].food,
      `${at(b)} vs ${home[n].at}, ${JSON.stringify(inv(b))} vs ${home[n].inv}, ${b.health}/${b.food} vs ${home[n].health}/${home[n].food}`)
  }
  check('and in survival mode', (await s.ask('execute as Kim if entity @s[gamemode=survival]', 300)).join(' ').includes('passed'))

  check('no MobbitMoshpit or Mobbits errors', s.exceptions().length === 0, s.exceptions().slice(0, 5).join(' | '))
  for (const b of Object.values(back)) await quit(b)
  failed = summary()
} catch (e) {
  console.log('ERROR ' + e.stack)
} finally {
  await s.stop().catch(() => {})
}
process.exit(failed ? 1 : 0)
