# Changelog

## 1.0.0

First release, for Minecraft 26.1 to 26.4 on Fabric and NeoForge.

- The creative inventory starts empty. Items appear in the creative tabs and search once you find them: pick-block, craft, smelt, pick up or take them from a chest.
- The server refuses creative requests for items you haven't found, so the rules hold even for players without the mod.
- Pick-block on a mob gives its spawn egg and counts as finding it.
- A message above the hotbar shows each new find and your count.
- `/discovery` commands to see progress, and for operators to unlock, forget, unlock everything, reset and reload.
- Per-world settings in `world/creativediscovery/config.json`, including shared discoveries for co-op, starting items and losing random discoveries on death.
- Challenge settings, on by default: creative players take damage, get hungry and can be attacked and killed, and dying forgets and destroys everything you were carrying.
