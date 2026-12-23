<!-- Modrinth listing for Creative Discovery. Paste everything below the line into the
     project's Description; the other fields are listed here for reference.
     Name: Creative Discovery
     Slug: creative-discovery
     Summary: Creative mode with an empty creative inventory. Find an item once and it's yours in creative from then on.
     Categories: Game Mechanics, Utility
     Environment: Server required, client optional
     License: LGPL-3.0-only
     Source: https://github.com/WBMJunior-Minecraft/creative-discovery
     Issues: https://github.com/WBMJunior-Minecraft/creative-discovery/issues
-->
---

Creative mode, but the creative inventory starts empty. You fill it by finding things.

Pick-block something, craft it, smelt it, pick it up or take it from a chest, and from then on it sits in your creative tabs with unlimited copies. Everything else stays hidden, so "beat the game in creative" or "build this contraption in creative" becomes a real challenge.

Minecraft 1.21.1 and 26.1 to 26.4, on Fabric (needs Fabric API) and NeoForge.

## How it works

- **The server decides.** Anything you really hold counts as discovered. The creative screen's "give me this item" request is refused for anything you haven't discovered, so the rules hold even for players who join without the mod (they just see the full menu and get refused).
- **With the mod on your game too,** undiscovered items are hidden from every creative tab and from search.
- **Pick-block is the main way in.** In creative, pick-block on a block gives you that block, and pick-block on a mob gives you its spawn egg. Both count right away.
- A message above the hotbar shows each new find: `Discovered: Oak Log (12 of 1,500)`.
- **Creative only.** Players in survival or adventure play the normal game: what they pick up isn't counted, and dying drops their items as usual.

## Challenge settings (on by default)

Creative still lets you fly and build, but mobs, lava, falls and hunger can kill you, and when you die everything you had on you is lost and has to be found again. Turn either off per world in the config.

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
| `creativeTakesDamage` | `true` | Creative players take damage, get hungry and are attacked by mobs, so they can die |
| `forgetCarriedOnDeath` | `true` | Dying forgets every item you were carrying, and those items are lost instead of dropped |
| `forgetOnDeath` | `0` | How many random discoveries you lose when you die |
| `startingItems` | `[]` | Item ids everyone starts with, like `"minecraft:dirt"` |

## Known limits

- An unlock covers the item, not its variants: finding one potion unlocks every potion, and one enchanted book unlocks every enchanted book.
- Players who join without the mod still take damage, but their game doesn't show the health bar.

## License

LGPL-3.0-only. Use it in any modpack, and fork it, as long as changes to Creative Discovery itself stay open source under the same license. By WBMJunior and Claude.

---

**Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!**
