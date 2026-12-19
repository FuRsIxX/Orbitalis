# Rendering, particles and assets

## What this part does

This part draws everything in Orbitalis that is not a plain block: the assembled launch pad and its moving arms, rockets in flight with their plumes and staging, the crew capsule and its live cockpit screen, blueprint ghosts, fluid levels, control room displays, and the CPU-painted map and photo textures. It also owns the mod's particles and the Python tools in `tools/` that write almost every model, texture, particle definition and sound in the resource pack.

## Where the code lives

Paths are relative to the repository root.

### Renderers (`src/main/java/com/orbitalis/client/render`)

- `CapsuleRenderer.java`: entity renderer of the crew capsule. Draws the rocket stack while the capsule rides it, the free capsule (shell, cabin, lander legs, parachute), reentry plasma, the cockpit screen, instruments and stick. Also hosts the shared effect helpers `submitStages`, `submitBoosters`, `submitPlume`, `submitGlow`, `submitPuffs`, `submitShockDiamonds`.
- `LaunchTableRenderer.java`: block entity renderer of the launch table. Draws the deck, flame trench, masts and LED halos, umbilical arms, gangways, blueprint ghosts, the engine light on the deck, and uncrewed rockets in flight. Its `submitPart` and `angleTo` are reused elsewhere.
- `ElevatorCabinRenderer.java`: the tower elevator cabin (two structure-part models).
- `GhostBlocks.java`: shared helper that draws blueprint ghosts.
- `ShipyardConsoleRenderer.java`: ghosts of the interstellar ship in its cradle, through `GhostBlocks.submitFocused`.
- `DerrickRenderer.java`: ghosts of an unfinished drill tower and the translucent preview of the drilled area.
- `FluidTankRenderer.java`: the liquid or gas volume of a modular tank, drawn by the master block only.
- `FluidSprites.java`: the vanilla still-water sprite, tinted to the fluid colour.
- `TankParticles.java`: `IClientBlockExtensions` that gives tank hit and break particles the texture of the fluid inside.
- `GlassDoorRenderer.java`: the sliding leaves of the glass door (the block model only carries rail and lintel).
- `RingDriveRenderer.java`: the rotating ring of the interstellar ship, block by block around the ship axis.
- `RoverRenderer.java`, `RotorDroneRenderer.java`: rover (chassis plus four steering wheels) and Titan drone (body plus eight counter-rotating rotors), built from models carried by a block that is never placed.
- `MissionDisplayRenderer.java`: the control room display wall (rectangles, labels, navigation map, spinning 3D rocket).
- `PadViewRenderer.java`: picture-in-picture model of a pad inside the control centre screen.
- `ModelCache.java`: cache of ready-to-draw block models.
- `IsoMap.java`, `AtlasMap.java`, `AtlasPainter.java`, `SoftClouds.java`, `StationGlobe.java`: the cubic, shaded map family (navigation map, atlas tiles, softened clouds, tracking station globe), painted on the CPU into `DynamicTexture`s.
- `SpacePhotos.java`, `SpacePhotoPainter.java`: observatory images, ray-marched through a block scene off the render thread. `SpacePhotoPainter.main` writes them all to a folder without the game.

### Particles (`src/main/java/com/orbitalis/client/particle`)

- `OrbitalisParticle.java`: the single class behind every mod particle, configured by its `Style` record.
- `PlanetParticle.java`: one always-visible particle that draws large sky bodies (a planet below the orbit, red dwarfs, Jupiter, the Milky Way).

### Related code outside these folders

- `src/main/java/com/orbitalis/OrbitalisClient.java`: registers renderers, picture-in-picture renderers, `TankParticles` and particle providers (`registerParticles`).
- `src/main/java/com/orbitalis/client/FlightCorridor.java`, `GuideTrail.java`, `DockingGuide.java`: the guidance trail pipeline. `SpaceTransition.java`: the Earth cover pipelines.
- `src/main/java/com/orbitalis/phase1/spaceport/LaunchEffects.java`: pad particles and sounds. `src/main/java/com/orbitalis/client/BreakupFx.java`: explosions.
- `src/main/java/com/orbitalis/core/registry/ModParticles.java` (particle types) and `core/config/ClientConfig.java` (`particleDensity`).

### Tools (`tools/`)

Run from the repository root as `python tools/<name>.py`. Many import each other (`generate_textures`, `generate_machine_models`, `generate_station`, `generate_exploration`); each docstring says what must run first. Output paths below are under `src/main/resources/assets/orbitalis`.

- `model_kit.py`: shared helpers, writes nothing (`build_tiled`, `whole_uv`, `check_overlaps`, `separate`, `display`).
- `generate_textures.py`: base 16x16 textures in `textures/block` and `textures/item`, machine GUI backgrounds in `textures/gui`; also the shared `write_png`, `rgb`, `SIZE`, `BLOCK_DIR`, `ITEM_DIR`.
- `generate_machine_models.py`: shared machine textures (animated ones get a `.mcmeta`) and its `EXTRAS` models in `models/block/machine`; home of `box`, `body`, `hatch`, `door` and the isometric `render` used for preview sheets.
- `write_machines.py`: sole writer of machine models and liveries (`MACHINES`, `ALWAYS_ON`), the water pump, drill tower pieces and `textures/entity/drill_preview.png`.
- `write_accumulators.py`, `write_solar_panels.py`: sole writers of the accumulators (one model per charge step) and solar panels.
- `write_fuel_ports.py`: only the `fuel_port_*` models of `generate_launch_pad.py`, plus the energy and data port details.
- `generate_launch_pad.py`: pad materials, the 3D part kit, and in `textures/entity` the deck images `launch_pad_{top,bottom,side,mouth}_1..5.png`, `led_glow.png`, `shockwave.png`, `exhaust_flame.png`, `exhaust_puff.png`.
- `generate_rocket_parts.py`: rocket building blocks (engines, tanks, fairing, cabin) and the blueprint icon.
- `generate_rocket_models.py`: assembled rocket sections per diameter in `models/block/rocket`, with their textures.
- `generate_capsule.py`: Mk1 capsule (whole, shell, cabin). `generate_capsule_variants.py`: Mk2 and Mk3 models and icons.
- `generate_consoles.py`, `generate_engineer_workbench.py`: the three workstations and test console; the engineer workbench.
- `generate_display_models.py` (`models/block/display`), `generate_tank_models.py` (`models/block/tank`), `generate_conduit_models.py` (`models/block/conduit`).
- `generate_station.py`, `generate_station_port.py`, `generate_ship.py`, `generate_shipyard.py`: station fittings and kit icons, the berthing port, interstellar ship blocks, shipyard console (`models/block/station`, `models/block/ship`).
- `generate_exploration.py`, `generate_drone.py`: lander, rover, ice drill, oxygen extractor (`models/block/exploration`) and the Titan drone.
- `generate_facilities.py`: space-centre building blocks (`models/block/facility`).
- `generate_titan.py`, `generate_europa.py`, `generate_proxima.py`, `generate_trappist.py`, `generate_kepler.py`, `generate_tarantula.py`: ground, flora and icons of each destination, plus sky-body sprites in `textures/particle`.
- `generate_spacesuits.py`: worn suits (`textures/entity/equipment`), suit and module icons, visors (`textures/misc`).
- `generate_components.py`: crafting component icons.
- `generate_methalox.py`: only the methalox files, taken from four other generators.
- `generate_particles.py`: 8x8 particle frames, every `particles/*.json`, `textures/particle/planet.png` and `textures/entity/engine_glow.png`.
- `generate_sounds.py`: converts the sound files in `tools/sounds/` into `sounds/` and rewrites `sounds.json`. User guide: `tools/sounds/LISEZ-MOI.md`.

### Asset folders

`src/main/resources/assets/orbitalis` holds `models/block/{conduit,display,exploration,facility,machine,rocket,ship,station,tank}`, `textures/{block,item,entity,gui,misc,particle}`, `particles/`, `sounds/{pad,capsule,station,explosion}`, `sounds.json`, `equipment/` and `lang/`. Blockstates, item definitions and simple cube models are not there: `OrbitalisModelProvider` (datagen) writes them to `src/generated/resources/assets/orbitalis` and points them at the tool-written models.

## How it works

### Extract, then submit

Renderers follow the 26.2 split: `extractRenderState` copies what is needed into a `State` (lists are copied, so a list changing mid-frame is harmless), and `submit` hands geometry to the `SubmitNodeCollector`. Hand-built geometry goes through `collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> ...)`. Render types in use:

- `RenderTypes.entityTranslucentEmissive(texture)`: every glow, plume, puff, shock diamond, debris quad, LED halo, deck light pool and the drill preview, with `LightCoordsUtil.FULL_BRIGHT`.
- `RenderTypes.entityCutout`: deck top, bottom and sides. `RenderTypes.textBackground()`: flat rectangles of screens and instruments. `RenderTypes.text(texture)`: textured rectangles (map tiles, fluid sprite on the block atlas).
- `Sheets.translucentBlockItemSheet()` / `cutoutBlockItemSheet()`: baked block quads drawn by hand (ghosts, ring drive). `RenderTypes.lines()` via `submitShapeOutline`: the ghost outline.

### Custom pipelines and guide trails

Two classes register their own `RenderPipeline` on `RegisterRenderPipelinesEvent`:

- `FlightCorridor.PIPELINE` (`orbitalis:pipeline/flight_corridor`): POSITION_COLOR quads, translucent blend, no culling, depth test `GREATER_THAN_OR_EQUAL` without depth write. `FlightCorridor.draw` builds a `MeshData`, opens its own `RenderPass` on the main target and draws indexed quads, in `RenderLevelStageEvent.AfterTranslucentBlocks`.
- `SpaceTransition.COVER_BLEND` and `COVER_DEPTH`: textured quads with `ALWAYS_PASS`; the first does not write depth while the Earth fades over the terrain, the second does once it is opaque.

`GuideTrail` builds the quads of both trails (ascent corridor and `DockingGuide`): a Catmull-Rom `smooth`, then `ribbon` (wide pale halo, narrow core, moving pulses and chevrons, width scaled by `Style.angular` so it keeps a similar screen size far away), plus `dashes` and `target`.

### Billboards

`submitBillboard`, `submitPuffs`, `submitShockDiamonds` and `submitStaging` in `CapsuleRenderer` take the camera orientation, bring the screen right and up axes into the local frame (inverse rotation of `poseStack.last().pose()`), and build quads on them. Drawn in the vehicle's own frame, plumes follow its tilt and speed exactly and never lag. Puff positions are computed from time alone, nothing is stored between frames. Colours come from the `FIRE`, `VAPOR` and `VACUUM_PLUME` palettes.

### ModelCache

`ModelCache.get(BlockState)` resolves a `BlockModelRenderState` once and reuses it. Entries are rebuilt every two seconds, so a resource reload is picked up without listeners; a new object is created on renewal because the old one may still be drawing. The pad parts (`LaunchTableRenderer.submitPart`), rocket sections, capsule, rover, drone, glass door and display rocket all go through it. `GhostBlocks` and `RingDriveRenderer` keep their own baked-quad caches; the ring uses `state.getSeed(cell)` so each block keeps its random model variant while spinning.

### Rockets in flight

A crewed rocket is drawn by its capsule (`CapsuleRenderer.submitRocket`) wherever it goes. `LaunchTableRenderer` draws only uncrewed rockets (`!table.carriesCabin()`) below `ASCENT_LIMIT`. Both call `CapsuleRenderer.submitStages` and `submitBoosters`.

`submitStages` cuts the parts list into stages at each `INTERSTAGE` (the interstage leaves with the stage it caps). `ages[stage]` is -1 while attached, else ticks since release. A released stage holds still for 4 ticks, then falls back and tumbles for `DROP_TICKS` (160). The lit stage is the first one still attached; after a drop the next engine waits `IGNITION_DELAY` (9 ticks) and ramps up over `IGNITION_RISE` (8). The `thin` argument (0 at ground, 1 in vacuum, ramping from 14 to 60 km) shapes the plume: a tight jet with shock diamonds while `thin < 0.35`, then wider, longer and paler with a `VACUUM_PLUME` puff cloud. Sections are drawn through `ModelCache` at full brightness.

`submitPlume` is 18 puffs, two flame cards (`submitFlame`: three crossed planes with `exhaust_flame.png`) and two glows whose halo fades in vacuum. The capsule adds the max-q vapour cone (`state.vapor`, roughly 7 to 17 km) and, after orbit insertion, `submitSeparation` (400 ticks) with the spent stage receding; `OrbitArrival` supplies it after the dimension change so the scene carries on.

### Launch and staging effects

Staging lives in `CapsuleRenderer`: `submitStaging` (pyro flash, gas rings and 16 spinning debris quads for `SEPARATION_FX_TICKS` = 40), `submitSpentStage` (retro rockets, cooling nozzle glow, venting), ullage puffs and the ignition flash of the next stage, and booster separation motors in `submitBoosters`. Reentry plasma, abort tower and lander plumes are drawn on the free capsule.

On the pad, `LaunchTableRenderer.submitEngineLight` draws the nozzle glow and an orange pool on the deck, and `glowing()` raises the structure's block light while engines burn. `LaunchEffects` spawns the particles of each phase (preparation from T-30, arm retraction at T-15, deluge at T-6, ignition at T-3, liftoff, then `CALM_TICKS` of aftermath) and plays the pad sounds.

### Ghost blocks

`GhostBlocks.submit` draws the two lowest layers (or the first `focus` entries for `submitFocused`) with their real model quads tinted `0x64BEE1FF`, up to `DETAILED` = 320 blocks. Everything else is a pale stained-glass silhouette whose faces touching another silhouette block are skipped. The lowest layer gets one merged yellow outline (cached, six plans at most).

### Screens and maps

The cockpit screen (`CapsuleRenderer.compose`) and the display wall (`MissionDisplayRenderer`) are lists of `Rect` and `Label` in screen points, drawn as one `textBackground` batch plus `submitText`. The cockpit recomposes every `REFRESH_TICKS` = 2 (ten times a second) and shares frozen copies between frames; screen, stick and instruments are skipped beyond 12 blocks. Map tiles are painted off the game thread; `AtlasMap` installs `INSTALLS_PER_FRAME` = 6 per frame and keeps `KEPT` = 180. `IsoMap` hands displays a list of `Prim` rectangles.

### Particle styles

Every mod particle except the planet is an `OrbitalisParticle` from `OrbitalisParticle.provider(Style, SpriteSet)`. A `Style` sets lifetime range, size and growth, gravity (negative rises), friction, end-of-life fade, starting alpha and these flags:

- `glowing`: always full bright, visible in the dark (flames, sparks, flash).
- `solid` (`asSolid()`): opaque pixels on the `OPAQUE` layer; it shrinks to nothing instead of fading. Used for big smoke and steam, so a dense cloud never wrongly hides the volutes behind it.
- `lit` (`asLit()`): born in the flames, orange and full bright for the first `LIT_SHARE` (35%) of its life, then whitens and takes the local light. Only `LAUNCH_BILLOW_LIT` uses it.
- `collides`, and `tumbled` (random roll; false keeps the image upright).

Size varies by plus or minus 25% per particle, and frames follow age (`setSpriteFromAge`). `blast_*`, `launch_billow` and `launch_billow_lit` reuse the frames of `trench_fire`, `launch_smoke` and `launch_steam`. `PlanetParticle` is re-added every client tick while needed and draws with `extractRotatedQuad` at a fraction of the render distance.

### Model conventions (`tools/model_kit.py`)

- No overlapping faces: `check_overlaps` counts coplanar, same-facing faces of two parts that overlap and must return 0; `separate` pulls the smaller face back by 0.2 px (less on thin parts).
- Block-sized pixels: `build_tiled` cuts parts larger than a block along the 16 px grid, gives each piece its own UV slice and drops the interior faces created by the cut. On rotated or stretched parts, `whole_uv` uses a central slice on thin axes, but only for material textures (`_MATERIAL`: steel, frame, truss...); pictures such as screens, dials and signs keep the whole image.
- Readable thumbnails: `display(lo, hi, ...)` scales and recentres the inventory, hand, ground and frame views of oversized models.
- Solid machine bodies: `generate_machine_models.body(height)` is full width and depth with a solid back (energy port) and bottom so cables and pipes connect cleanly; `hatch()` adds half-pixel framed hatches on the front. `write_machines.py` keeps the same rule: a nearly full cube, front screen and grille recessed half a pixel, relief only on front and top.
- Models face north; the game rotates them. The `emissive` argument sets `light_emission: 15`; models that overflow their block (`capsule`, `parachute`) set `ambientocclusion: false`.

## Asset rules

Generated by `tools/`: nearly all of `models/block/*`, `textures/*`, `particles/*.json`, `sounds/*` and `sounds.json`. Not from tools: blockstates and item definitions (datagen, `runData`), `lang/` and `equipment/*.json`.

Never rerun a generator blindly. Each script rewrites every file it covers, and the files on disk do not all match the current scripts:

- `textures/gui/*.png` moved to a dark theme in commit 9134eb7 (2026-11-27), but `generate_textures.py`, unchanged since 2026-10-27, still paints the light vanilla palette (`GUI_FILL = #C6C6C6`), and `MachineScreen` takes its palette from the dark images. A full run would bring the light windows back.
- Dates are scattered: the deck images and `led_glow.png` date from 2026-10-08 and `exhaust_flame.png` from 2026-10-11, although `write_decks()` rewrites them all and `generate_launch_pad.py` last changed on 2026-10-27. Outputs are refreshed one function at a time, and subset writers exist for that (`generate_methalox.py`, `write_fuel_ports.py`, `generate_shipyard.py`).

Before running a generator, compare its target files' dates with its last run; anything newer was probably edited by hand, so set it aside or call only the function you need. Try a modified generator on a throwaway copy first.

Sounds come from the user's own files in `tools/sounds/orbitalis sound/{pad,capsule,station}` and `tools/sounds/explosion/`. `generate_sounds.py` converts them to mono Ogg Vorbis, brings each to a target loudness in LUFS (`PAD_LEVELS`, `DEDICATED`, `EXPLOSION_LEVELS`), caps peaks (`CEILING` = 0.85), keeps loop seams (`LOOPS`, with a crossfade for `SEAMLESS`) and copies a mono `.ogg` dropped in `pad/` unchanged. Pad sounds without a file are synthesised; dedicated sounds without a file stay silent. Arguments: none (everything, `sounds.json` rebuilt from scratch), sound names, `dedies` or `explosions`. It needs ffmpeg (or the `FFMPEG` variable). Do not edit `sounds/` or `sounds.json` by hand. When a file's length changes, update `DEPLOY_TICKS` (`CapsuleSounds`), `ALARM_REPEAT_TICKS` or `OVERPRESSURE_SOUND_TICKS` (`LaunchTableBlockEntity`).

## Tests and previews

Rendering has no automated tests; it is checked with screenshots. `src/main/java/com/orbitalis/client/dev/WorldPreview.java` runs only with `-Porbitalis.worldPreview=true`, builds scenes, saves each `Shot` to `run/world_preview/screenshots` and quits; `-Porbitalis.previewOnly=name,prefix_*` keeps matching shots. `tm_*` shots use the test map.

- Launch and staging: `tm_fx_launch`, then `tm_fx_00` to `tm_fx_39`, `tm_fx_climb_00` to `03`, `tm_fx_follow_00` to `89` (following the rocket through staging); `tm_side_launch`, `tm_side_00` to `25`, `tm_side_pad_00` and `01` (the whole arc from the side and the ground). Older pad sequence: `countdown_arms`, `deluge`, `ignition`, `liftoff`, `ascent`, `aftermath`, `ascent_NN`.
- Explosions: `breakup_a` to `breakup_e`, `boom_near`, `boom_mid`, `boom_far`, `boom_far_gas`, `pressure_burst`.
- Lights and ghosts: `pad_night`, `mast_night*`, `lamps_front`, `crewed_beacons*`, `pad_plan`, `tm_orbit_port_ghost*`.
- Capsule: `crewed_cockpit*`, `orbit_cockpit_*`, `orbit_mk2_*`, `orbit_mk3_*`, `capsule_chute`, `orbit_returnf_NN`.
- Icon sheets (`ItemSheetScreen`, slots four times larger): `item_icons`, `machine_icons`, `ship_icons`, `exoplanet_icons`, `remade_icons`, `solar_icons`.
- Models in the world: `machines_a` to `machines_d`, `machines_front`, `machines_back`, `pad_blocks*`, `rocket_parts*`, `workstations*`, `tm_rockets*`, `tm_boosters*`.
- Others: `depot_tanks` (fluids), `rover_*`, `titan_drone*`, `tm_orbit_ring_*`, `iso_map*`, `atlas_*`, `tracking_screen_globe`, `observatory`, `catalogue_*`, `orbit_planet`, `tm_*_orbit_view`.

On the Python side, `generate_machine_models.py apercu.png` and `generate_launch_pad.py` with up to three file names (textures, model kit, deck) draw preview sheets without the game, and `check_overlaps` prints every overlapping face during generation.

## Gotchas

- Depth is reversed-Z in this version: nearer means a larger depth value. That is why the corridor pipeline compares with `GREATER_THAN_OR_EQUAL`; a `LESS_THAN_OR_EQUAL` copied from older code would hide the trail behind everything. It does not write depth, so it never masks what lies behind it.
- Translucent order: `MissionDisplayRenderer` gives each run of same-texture map rectangles its own `collector.order(1 + run)`; without it the engine regroups by image and a dark seam shows along tile edges. Screen layers are pushed toward the viewer by `layer * 0.02` (display) or `0.03` (cockpit), labels further still.
- Billboards, LED halos, flame planes and fluid faces are emitted in both windings, and `PlanetParticle` draws two back-to-back quads, so they show whatever way the game sorts or culls faces.
- Coplanar faces flicker: ghosts are shrunk by `SHRINK` (0.004), arms start `FACE_GAP` (0.03) off the tower, the deck sits at 1.004 with 0.002 margins, and the LED halo is moved slightly toward the viewer so the LED does not cut it.
- Emissive lighting: effects use `entityTranslucentEmissive` with full brightness, and rocket sections in flight are drawn full bright ("lit by daylight"). The game has no moving lights, so engine glow raises the block light of the pad itself (`glowing()`). Arm light is sampled in the open air above the first arm: sampled inside the structure it was zero and the arms looked dark and bluish. The capsule cabin never drops below block light 13 (`CABIN_LIGHT`).
- Arms, gangways and hoses are built from 16, 8, 4, 2 and 1 px span models (`submitRun`) so textures never stretch; add spans rather than scaling a part.
- Culling: the pad renders off screen with `AABB.INFINITE` and a 384-block view distance; the capsule always renders while it follows its rocket; tank, ring and display walls widen their boxes. `PlanetParticle` is anchored 4 blocks in front of the camera, or the particle engine would cull it, and its disc stays within the render distance or the black orbital fog would erase it.
- The `SPRITE_*` indices of `PlanetParticle` must match the order of `particles/planet.json` (written by `generate_particles.py`, 13 entries).
- Particle counts: `ModParticles` types created with `true` (big smoke, flames, flash, billows, planet) are spawned with `addAlwaysVisibleParticle` and seen from afar; small ones (`LaunchEffects.near`) only exist for nearby players. `particleDensity` (0 to 2, default 1) scales `LaunchEffects.power` and the capsule's exhaust, reentry and abort trails (`Math.ceil(n * density)` per tick). `BreakupFx`, machines, life support, rover and drone particles do not read it.
- A `volume` below 1 in `sounds.json` also shortens hearing range (comment on `VOLUMES` in `generate_sounds.py`): set loudness with the LUFS targets instead.

## Open work and known limits

- `capsule_burn` (orbital manoeuvre thrust) is still unticked in `tools/sounds/SONS A IMPORTER.txt`; the manoeuvre borrows the hydraulic pad sound.
- In vacuum dimensions `PlanetParticle` only replaces the sky bodies when a shader pack has taken over the sky; otherwise `SkyBodies` draws them.
- The `rocket_hull_*` textures now only serve nozzle lips, rails and grid fins (`generate_rocket_models.py` docstring).
- The Python preview `render` shows textures written by another tool as bare metal.
