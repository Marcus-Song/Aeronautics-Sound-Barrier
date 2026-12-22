# Aeronautics: Sound Barrier

Sonic booms, vapour cones and shock rings for fast **Sable / Create Aeronautics** physics structures.

Minecraft 1.21.1 · NeoForge 21.1 · client-side (servers do not need it)

## What it does

| Phase | Effect |
|---|---|
| Transonic (from Mach 0.85) | A vapour cone wraps the craft, strongest right at Mach 1 |
| Breaking the barrier | One sonic boom, expanding shock rings with a flash, a camera jolt and ~8 s of rushing wind / rumble on board |
| Supersonic | A Mach cone at the nose whose angle follows the Mach number |
| Outside observers | A distance-picked boom that arrives after the sound has travelled to them; one boom per fly-by |

- The boom fires once per breakthrough. It re-arms only after the craft has stayed below the transonic start for 2 s.
- Speed is measured on each client over a 10-tick window, so network jitter does not cause extra booms.
- Effects are sized to the craft's own block bounds and flight direction.
- Rendering uses a few textured meshes, no particles.

![Showcase](showcase.png)

## Configuration

`config/soundbarrier-client.toml`

- `speedOfSound` (default 100 m/s, i.e. 5 blocks/tick; real air is 343)
- `transonicStart`
- volumes
- `hearingRange`
- effect opacity and `effectScale`
- camera shake
- `debugHud`: Mach readout in the action bar while seated

## Requirements

- [Sable](https://modrinth.com/mod/sable) 2.x (comes with Create Aeronautics)

## Building

The project compiles against Sable, which is not redistributed here. Copy these two jars into `libs/` and run `./gradlew build`:

- `sable-neoforge-1.21.1-2.0.6.jar` (from your mods folder)
- `sable-companion-common-1.21.1-1.6.0.jar` (inside the Sable jar, under `META-INF/jarjar/`)

The result is in `build/libs/`.

## Credits and licence

- **Sounds: Kiriha982.** The six boom / wind sounds are from ProjecT MACH, used unmodified under CC BY-NC-SA 4.0.
- **Effect textures: Kiriha982.** `vapor_cone`, `shock_cone` and `shockwave_ring` are from ProjecT MACH, used unmodified under CC BY-NC-SA 4.0.
- Sounds and textures are used with Kiriha982's permission.
- `CREDITS.txt` lists every file.

Author: Marcus-Song. Licensed under **CC BY-NC-SA 4.0** (see `LICENSE`): non-commercial use only, share alike, credit the authors.
