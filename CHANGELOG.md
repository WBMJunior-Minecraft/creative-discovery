# Changelog

## 1.0.2

First release for Minecraft 1.21.1, on Fabric and NeoForge, with every feature of 1.0.2 for 26.x. The notes below and under older versions are from the 26.x releases.

- On 1.21.1 pick-block and the creative screen ask the server for an item in the same way, so the server looks at what's in front of the player to tell a pick from a request for something undiscovered. This works for players without the mod too.
- Credits WBMJunior as the author, with Claude as co-author, in the mod's details, README and Modrinth description.
- The creative screen now checks what's inside bundles, shulker boxes and other containers, and loaded crossbows. Before, a saved hotbar from another world could bring in a discovered bundle full of undiscovered items.
- Dying in creative now also forgets items left in the crafting grid and items inside carried bundles and shulker boxes. Before, those survived the "forget carried items" rule.
- A discoveries.json or config.json that can't be read is kept as a .broken copy instead of being overwritten. Before, one typo or a damaged file meant every discovery in it was lost at the next save.
- Items from a mod that was removed no longer count toward "12 of 1,500" and are never picked as a random item to forget. They stay saved in case the mod comes back.
- Very large modpacks: the full discovery list is sent in parts. A list over about 32,000 items was bigger than Fabric API allows in one packet, which would drop the player.

## 1.0.1

- Creative Discovery now only acts on players in creative mode. In 1.0.0, a death in survival or adventure forgot the items the player carried and destroyed them instead of dropping them, and items picked up in survival counted as discovered. Survival and adventure now play as normal.

## 1.0.0

First release, for Minecraft 26.1 to 26.4 on Fabric and NeoForge.

- The creative inventory starts empty. Items appear in the creative tabs and search once you find them: pick-block, craft, smelt, pick up or take them from a chest.
- The server refuses creative requests for items you haven't found, so the rules hold even for players without the mod.
- Pick-block on a mob gives its spawn egg and counts as finding it.
- A message above the hotbar shows each new find and your count.
- `/discovery` commands to see progress, and for operators to unlock, forget, unlock everything, reset and reload.
- Per-world settings in `world/creativediscovery/config.json`, including shared discoveries for co-op, starting items and losing random discoveries on death.
- Challenge settings, on by default: creative players take damage, get hungry and can be attacked and killed, and dying forgets and destroys everything you were carrying.
