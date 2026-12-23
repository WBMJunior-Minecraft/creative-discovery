<!--
Modrinth page for Creative Discovery. Paste everything below this comment into the project's Description.
This copy already lists Minecraft 1.21.1. Use it once the 1.21.1 version is released, and copy it to the main branch then.

Name: Creative Discovery
Slug: creative-discovery
Summary: Creative mode with an empty creative inventory. Find an item once and it's yours in creative from then on.
Categories: Game Mechanics, Utility
Environment: Server required, client optional
License: LGPL-3.0-only
Source: https://github.com/WBMJunior-Minecraft/creative-discovery
Issues: https://github.com/WBMJunior-Minecraft/creative-discovery/issues
-->

Creative mode, but the creative inventory starts empty and you fill it by finding things.

Pick-block something, craft it, smelt it, pick it up or take it from a chest, and from then on it sits in your creative tabs with unlimited copies. Everything else stays hidden, so "beat the game in creative" or "build this contraption in creative" becomes a real challenge.

## At a glance

- **Minecraft:** 1.21.1, and 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge
- **Install on:** the server. Players can add it to their own game too, so undiscovered items are hidden. For singleplayer, your own game is all you need

## What it does

- **Unlocks what you find:** anything you really hold in creative counts as discovered, and it stays unlocked in that world.
- **Keeps the rules on the server:** requests for items you haven't discovered are refused, so the rules hold even for players who join without the mod.
- **Hides the rest:** with the mod on your game too, undiscovered items are left out of every creative tab and of search.
- **Shows your progress:** a message above the hotbar marks each new find, like `Discovered: Oak Log (12 of 1,500)`.
- **Adds a challenge (on by default):** you can still fly and build, but mobs, lava, falls and hunger can kill you, and when you die everything you had on you is lost and has to be found again. You can turn either part off for each world.
- **Leaves other modes alone:** players in survival or adventure play the normal game.

## How to use it

Pick-block is the main way in. In creative, pick-block on a block gives you that block, and pick-block on a mob gives you its spawn egg. Both count right away.

| Command | Who | What it does |
| --- | --- | --- |
| `/discovery` | Everyone | How many items you've found, and your latest finds |
| `/discovery progress <player>` | Everyone | The same for someone else |
| `/discovery unlock <player> <item>` | Operators | Gives a discovery |
| `/discovery forget <player> <item>` | Operators | Takes a discovery away, and any copies they hold |
| `/discovery unlockall <player>` | Operators | Unlocks every item |
| `/discovery reset <player>` | Operators | Starts them over from the starting items |
| `/discovery reload` | Operators | Reloads this world's settings |

## Settings

Each world has its own `creativediscovery/config.json` in the world folder, made the first time the world loads.

| Setting | Default | What it does |
| --- | --- | --- |
| `enabled` | `true` | Turns the rules on or off for this world |
| `announceDiscoveries` | `true` | Shows the message above the hotbar for new finds |
| `sharedDiscoveries` | `false` | Every player shares one list, for co-op |
| `creativeTakesDamage` | `true` | Creative players take damage, get hungry and are attacked by mobs, so they can die |
| `forgetCarriedOnDeath` | `true` | Dying forgets every item you were carrying, and those items are lost instead of dropped |
| `forgetOnDeath` | `0` | How many random discoveries you lose when you die |
| `startingItems` | `[]` | Item ids everyone starts with, like `"minecraft:dirt"` |

## Good to know

- On NeoForge, 1.21.1 needs 21.1.60 or newer.
- An unlock covers the item, not its variants: finding one potion unlocks every potion, and one enchanted book unlocks every enchanted book.
- Players who join without the mod see the full creative menu, and still take damage, but their game doesn't show the health bar.

## Thank you

Thank you for giving Creative Discovery a try. If something isn't working or you have an idea, please feel free to tell me on [GitHub](https://github.com/WBMJunior-Minecraft/creative-discovery/issues).

Made by WBMJunior, with Claude as co-author. Licensed under LGPL-3.0: you're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license.

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
