# Creative Discovery

Creative mode, but the creative inventory starts empty. You fill it by finding things.

Pick-block something, craft it, smelt it, pick it up or take it from a chest, and from then on it sits
in your creative tabs with unlimited copies. Everything else stays hidden, so "beat the game in creative"
or "build this contraption in creative" becomes a real challenge.

Minecraft 26.1 to 26.4, on Fabric and NeoForge.

## How it works

- **The server decides.** Anything you really hold counts as discovered. The creative screen's
  "give me this item" request is refused for anything you haven't discovered, so the rules hold
  even for players who join without the mod (they just see the full menu and get refused).
- **With the mod on your game too,** undiscovered items are hidden from every creative tab and from search.
- **Pick-block is the main way in.** In creative, pick-block on a block gives you that block,
  and pick-block on a mob gives you its spawn egg. Both count right away.
- A message above the hotbar shows each new find: `Discovered: Oak Log (12 of 1,500)`.
- **Creative only.** Players in survival or adventure play the normal game: what they pick up isn't counted, and dying drops their items as usual.

## Commands

| Command | Who | What it does |
| --- | --- | --- |
| `/discovery` | everyone | How many items you've found, and your latest finds |
| `/discovery progress <player>` | everyone | The same for someone else |
| `/discovery unlock <player> <item>` | operators | Gives a discovery |
| `/discovery forget <player> <item>` | operators | Takes a discovery away, and any copies they hold |
| `/discovery unlockall <player>` | operators | Unlocks every item |
| `/discovery reset <player>` | operators | Starts them over from the starting items |
| `/discovery reload` | operators | Reloads this world's config |

## Settings

Each world has its own `world/creativediscovery/config.json`, made the first time the world loads:

| Setting | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | Turns the rules on or off for this world |
| `announceDiscoveries` | `true` | Shows the message above the hotbar for new finds |
| `sharedDiscoveries` | `false` | Every player shares one list, for co-op |
| `creativeTakesDamage` | `true` | Creative players take damage, get hungry and are attacked by mobs, so they can die. Flight and the creative inventory stay |
| `forgetCarriedOnDeath` | `true` | Dying forgets every item you were carrying, and those items are lost instead of dropped |
| `forgetOnDeath` | `0` | How many random discoveries you lose when you die (copies you hold go too) |
| `startingItems` | `[]` | Item ids everyone starts with, like `"minecraft:dirt"` |

Discoveries are saved in `world/creativediscovery/discoveries.json`.

Starting items are never forgotten. With `sharedDiscoveries` on, anything forgotten is forgotten for
everyone, and copies other players hold in creative go too.

## Challenge settings

`creativeTakesDamage` and `forgetCarriedOnDeath` are made to be used together: creative still lets you
fly and build, but mobs, lava, falls and hunger can kill you, and everything you had on you has to be
found again.

- Fall damage only counts once you stop flying: flying itself resets the fall.
- Players who join without the mod still take damage, but their game doesn't show the health bar.

## Known limits

- An unlock covers the item, not its variants: finding one potion unlocks every potion, and one
  enchanted book unlocks every enchanted book.
- The creative screen can still edit an unlocked item's data, as in vanilla.
- With `creativeTakesDamage`, hostile mobs, neutral mobs you anger (wolves, endermen, zombified
  piglins), iron golems and phantoms treat you as fair game. Mobs that only flee from or watch
  players, like foxes, still behave as they do around a creative player.

## Building

Java 25. Build one Minecraft version at a time:

```
./gradlew build -Pmc=26.3
```

The versions are in `versions/`. Jars land in `fabric/build/libs` and `neoforge/build/libs`.
GitHub Actions builds all four versions on every push and starts a server on each loader. That
server also runs a play test: a test player joins over an in-memory connection, and the server
checks damage, hunger, falls, a zombie, a wolf and death with the challenge settings off and on,
next to a survival player as the baseline. A second player then dies in survival, to check they keep
their discoveries and drop their items as usual. Run it yourself with `CD_SELFTEST=1 ./gradlew
:fabric:runServer -Pmc=26.4` (or `:neoforge:runServer`); the log ends with `CD SELFTEST PASSED`
or the steps that failed.

## License

LGPL-3.0-only. See [LICENSE.md](LICENSE.md) (the same terms as COPYING.LESSER) and [COPYING](COPYING). You can use Creative
Discovery in any modpack, and fork it, as long as changes to Creative Discovery itself stay open
source under the same license.

By WBMJunior and Claude.

---

**Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!**
