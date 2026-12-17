# UndergroundArtists (Paper 1.21.11, Java 21)

Roll one of 8 underground artists. Each has a passive and 3 abilities, scaling Hype Levels, Flow State,
a trust system, Music Notes, an Artist Shuffler, and a fully custom-textured menu.

## Build with GitHub
1. Create a repo and push this folder (keep the `.github` and `resourcepack` folders).
2. Open the **Actions** tab. Every push builds the jar and the resource pack.
3. Download the artifacts: `UndergroundArtists-plugin` (jar) and `UndergroundArtists-resourcepack` (zip + `pack.sha1`).
4. For permanent links: `git tag v1.0.0 && git push --tags`. The Release will contain the jar, the pack zip and the SHA-1.

## Install
1. Put `UndergroundArtists.jar` in `plugins/`, start the server once.
2. Edit `plugins/UndergroundArtists/config.yml`:
   ```yaml
   resource-pack:
     enabled: true
     url: "https://github.com/<you>/<repo>/releases/download/v1.0.0/UndergroundArtistsPack.zip"
     sha1: "<contents of pack.sha1>"
     required: true
   ```
   (Set `url` empty and `assume-loaded: true` if you'd rather set the pack in `server.properties`.)
3. Restart. Players get the pack on join.

Resource pack (format 75 = Minecraft 1.21.11): GitHub generates it for you during the build by running
`python tools/generate_pack.py`, so there is no `resourcepack/` folder to upload. Edit that script to restyle the textures.

## Controls
- Hold the **Artist Mic**: right-click = ability 1, sneak + right-click = ability 2, F = ability 3.
- `/artist` opens the menu (abilities, unlocks, cooldowns, trust, shuffler). `/artist info` prints it in chat.
- A cooldown HUD shows above your hotbar while you hold the Mic.
- Ability 2 and 3 unlock with Music Notes (click the locked icon in the menu, or right-click a note).
- `/trust <player>`, `/trust remove <player>`, `/trust list`, `/untrust <player>`.
- Admin: `/artist set <player> <artist>`, `/artist give <note|shuffler|mic|pizza> [player] [amount]`.

## Rules in short
- Cooldowns: every ability is 20s+ and stronger abilities are longer (ability 3 is 52-65s). Hype Level and Flow State
  shave 5% per level off, never below `min-cooldown-seconds`.
- Hype Level = 1 + kills / 3 (max 5). Higher = stronger abilities.
- Flow State: 5 melee hits in a row (max 2.5s between hits) = Strength II + abilities at +2 levels for 15s.
- Music Notes: expensive craft or 50% drop on player kills.
