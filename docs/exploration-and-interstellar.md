# Planets, exploration and interstellar travel

## What this part does

This part covers every world beyond Earth and what you do there. It defines the Moon, Mars, Titan, Europa and four exoplanet worlds (Proxima b, TRAPPIST-1 e, Kepler-452b, Tarantula b) with their orbits, the robotic missions sent to them, the rover, the rotor drone, the Europa cryobot, ISRU machines, planetary bases and soil samples. It also covers the interstellar ship built at the orbital shipyard, its warp jump to another star (or another galaxy), the shuttle that lands on the exoplanet, and the fusion reactor that makes exotic matter possible.

## Where the code lives

All paths are under `src/main/java/com/orbitalis/` unless they start with `src/` or `tools/`.

Bodies and dimensions
- `phase2/survival/SpaceRules.java`: dimension keys (`MOON`, `MARS`, `TITAN`, `EUROPA`, `PROXIMA_B`, `PROXIMA_ORBIT`, `TRAPPIST_1E`, `TRAPPIST_ORBIT`, `KEPLER_452B`, `KEPLER_ORBIT`, `TARANTULA_B`, `TARANTULA_ORBIT`), `isX(level)` checks, `gravityOf`, `isVacuum`, `isUnbreathable`, first-walk rewards.
- `phase3/celestial/CraterFeature.java`: impact craters with a regolith rim; Moon craters of radius 5+ may hold lunar ice.
- `phase3/celestial/EuropaTerrainFeature.java`: Europa lineae (`chaos=false`) and chaos terrain (`chaos=true`).
- `phase3/celestial/ProximaBiomeSource.java`: tidally locked Proxima b, day side east, night side west, twilight band around x = 0.
- `phase3/celestial/ProximaPlantBlock.java`, `TrappistPlantBlock.java`, `KeplerPlantBlock.java`, `TarantulaPlantBlock.java`: exoplanet flora, each with a static `grows(ground)` rule.
- `phase3/celestial/TideGrassBlock.java`: TRAPPIST-1 e seagrass, water only, no bonemeal.
- `phase3/celestial/TarantulaCrystalBlock.java`: glowing crystal cluster, randomly rotated.
- `core/registry/ModFeatures.java` and `core/registry/ModBiomeSources.java`: register the features above and the `orbitalis:proxima` biome source.
- `phase1/satellite/CelestialBody.java`: bodies to discover at the observatory, with their `Travel` sheets (`PROXIMA_B`, `TRAPPIST_1E`, `KEPLER_452B`, `LARGE_MAGELLANIC_CLOUD`).
- `src/main/resources/data/orbitalis/dimension/`, `dimension_type/`, `worldgen/` (biome, configured_feature, placed_feature, noise_settings, density_function/kepler), `world_clock/space.json`: hand-written JSON for all worlds.

Exploration vehicles and probes
- `phase3/exploration/ProbeMissions.java`: uncrewed missions (orbiter, lander, sample return, entry probe, warp probe) and their rewards.
- `phase3/exploration/RoboticLanderBlock.java`: the lander block placed on the surface by a lander mission.
- `phase3/exploration/RoverEntity.java`, `RoverItem.java`, `RoverModelBlock.java`: the Apollo-style rover, its folded item, and the never-placed block that carries its models.
- `phase3/exploration/RotorDroneEntity.java`, `RotorDroneItem.java`, `RotorDroneModelBlock.java`: the Dragonfly-style rotor drone.
- `phase3/exploration/CryobotBlock.java`, `CryobotBlockEntity.java`: the Europa ice-melting probe.
- `phase3/exploration/IsruBlock.java`, `IsruBlockEntity.java`: ice drill and Mars oxygen extractor.
- `phase3/exploration/BaseKitItem.java`: builds a pressurised base module on a planet.
- Crewed landing and liftoff live in `phase2/flight/CapsuleEntity.java` (see docs/flight-and-return.md).

Samples
- `phase3/exploration/SampleContainerItem.java`: takes a soil sample, turns into the box of the current world.
- `phase3/exploration/SampleItem.java`: the sample box, enum `Body` with first/next analysis points.

Interstellar ship and warp
- `phase3/interstellar/ShipPlan.java`: the ship blueprint (42 blocks, eight sections), the shipyard cradle and bay.
- `phase3/interstellar/ShipyardConsoleBlock.java`, `ShipyardConsoleBlockEntity.java`: shipyard console, ghosts, progress, `build`.
- `phase3/interstellar/ShipSystems.java`: reads the ship's state from the world (hull, core charge, ring drive, pods, trays, helm).
- `phase3/interstellar/ShipHelmBlock.java`: the bridge helm, opens the helm screen.
- `phase3/interstellar/ShipJump.java`: jump checks, countdown, warp lead, block-by-block transfer, shuttle launch.
- `phase3/interstellar/ShipDestination.java`: `PROXIMA`, `TRAPPIST`, `KEPLER`, `MAGELLAN` with orbit, planet, seas and cost.
- `phase3/interstellar/ShipVoyages.java`: saved data, one voyage per agency.
- `phase3/interstellar/WarpCoreBlock.java`: two-high warp core, `CHARGE` 0 to 8 exotic matter.
- `phase3/interstellar/RingDriveBlock.java`, `RingDriveBlockEntity.java`, `RingSegmentBlock.java`: spinning ring and on-board gravity.
- `phase3/interstellar/HibernationPodBlock.java`: respawn point aboard. `TwoHighBlock.java`: base class for the pod and the core.
- `phase2/station/ModuleType.java` (`SHIPYARD`) and `StationModules.java`: the shipyard module and its cradle of trusses.
- Client: `client/WarpFx.java` (warp staging), `client/WarpLoadingScreen.java` (hides the loading screen), `client/SpaceSky.java` (calls `WarpFx.renderTunnel` and `renderStreaks`), `client/particle/PlanetParticle.java` (stars and planets in exoplanet skies), `client/screen/ShipHelmScreen.java`, `client/screen/ShipyardScreen.java`.
- Renderers in `client/render/`: `RoverRenderer`, `RotorDroneRenderer`, `RingDriveRenderer`, `ShipyardConsoleRenderer`.

Propulsion
- `phase3/propulsion/FusionReactorBlock.java`, `FusionReactorBlockEntity.java`: helium-3 plus hydrogen fusion, 1200 FE/t.

## How it works

Reaching each body. Crewed flights go through `CapsuleEntity`. In Earth orbit the transfer key arms a node, and `tickNode` calls `translunar`, `transmars`, `transtitan` or `transeuropa` depending on the capsule flag (`isLunar`, `isMartian`, `isTitanian`, `isEuropan`) and the launcher's reach (`canReachMoon` and so on). The Moon and Europa use powered descent (`Phase.LUNAR_DESCENT`, no air), Mars uses `MARS_ENTRY` then powered descent, Titan uses `REENTRY` and parachutes like Huygens. First landings pay milestone rewards (`moon_landing`, `mars_landing`, `titan_landing`, `europa_landing`).

Leaving. Landed on any of these worlds, `tickMoonDeparture` waits for the pilot to hold the launch key for `LAUNCH_HOLD_TICKS` (60), then `tickLunarAscent` climbs and calls `enterOrbit`. A shuttle calls `returnToShip` instead.

Robotic missions. `LaunchTableBlockEntity` calls `ProbeMissions.onFlight` at the end of a successful flight. The payload must reach `Mission.reach`, exoplanet targets must be discovered (`SatelliteManager.isDiscovered`), and the first mission of each kind per body completes a milestone (`mapped_`, `landed_`, `returned_`, `entered_` plus body id). Landers call `land`, which generates the chunk 32 blocks east of the pad and places `ROBOTIC_LANDER` on the ground. Missions to Venus, Mercury, Jupiter and Saturn, the Titan entry probe and the Europa orbiter carry a null dimension: they never land. Warp probes to Proxima b, TRAPPIST-1 e and Kepler-452b only need `GEO_TRANSFER`.

Rovers. `RoverItem.useOn` (research `rovers`) spawns a `RoverEntity`, a `LivingEntity` you ride. W/S drive (reverse at half speed), A/D turn 4 degrees per tick, step height 1. The battery (`MAX_CHARGE` 6000 ticks) drains while driving and recharges when the rover sees the sky. Gravity is `0.08 * SpaceRules.gravityOf(level)`. A punch returns it to the inventory. Wheel spin, steering, pitch, roll and dust are client-only in `animate()`.

Drones. `RotorDroneItem` (research `rotorcraft`) places a `RotorDroneEntity`. Right-click calls `launch`, which picks a site within `range(level)` (0 in vacuum, 96 on Titan, 40 on Mars, 48 elsewhere), preferring one 32+ blocks from any visited site and never in a fluid, then cruises 14 blocks above the highest terrain sampled on the way. The state machine runs `CLIMB_OUT, OUTBOUND, DESCEND_SITE, SURVEY, CLIMB_BACK, RETURN, LAND`, then recharges for 600 ticks. New sites pay 25 points on Titan and 15 on Mars, plus 150 for the agency's first flight (`first_drone_flight`). Sorties over 3000 ticks snap home.

Cryobot. `CryobotBlock` (research `cryobot`) records the placer's agency. `CryobotBlockEntity.serverTick` only advances on Europa: 12,000 ticks for 20 km of ice, with steam particles. At the end, `reachOcean` pays 2000 points the first time (`europa_ocean`, signs of life) and 100 after. It is a progress counter: no blocks are dug.

ISRU and bases. `IsruBlockEntity.measure` runs every second. The ice drill counts ice blocks under it on the Moon and Mars (0.5 mB/t each, max 5) and outputs water; on Titan it counts liquid methane sources and outputs liquid methane. The oxygen extractor makes 2 mB/t on Mars only. Output is pushed to neighbouring fluid handlers. `BaseKitItem` (research `planetary_bases`) works on the Moon, Mars, Titan and Europa: it calls `StationManager.build` and adds an airlock door on the south side.

Samples. `SampleContainerItem.useOn` (research `sample_return`) works on solid natural ground of the Moon, Mars and the four exoplanets. `SampleItem.use` analyses the box in the Overworld only (milestone `analysed_<id>`); station lab racks give half as much again (`LabRackBlockEntity`).

Building the interstellar ship. A `SHIPYARD` station module builds a control room and an open cradle (`ShipPlan.cradle`). The `ShipyardConsoleBlockEntity` is `linked()` when the first cradle corner truss is loaded and present. The ship origin is 3 blocks behind the console, one up, bow pointing away from it. On the client, `clientTick` lists missing pieces every 10 ticks as ghosts, current section first, drawn by `ShipyardConsoleRenderer`. On the server, `serverTick` re-orients placed blocks to the plan without touching their contents. The screen sends `ShipyardActionPayload` (`SECTION` or `ALL`) and `build` places pieces from the player's inventory (free in creative), with two-high blocks placed whole through `TwoHighBlock.place`. Sections run stern to bow: airlock, engineering (warp core, life support, batteries, 12 solar panels), ring, hibernation (4 pods), laboratory, hangar (shuttle docking port), greenhouse (8 trays), bridge (helm and two terminals).

Ring and gravity. Right-clicking the `RingDriveBlock` calls `toggle`. `start` finds the ship through the helm position, checks every ring piece and swaps them for invisible `RingSegmentBlock`s; `RingDriveRenderer` draws the rotating ring. The angle depends only on game time, start tick and stop tick, so client and server compute it independently. `slowDown` picks a stop tick so the ring ends on a quarter turn, then `halt` restores the blocks. While it spins, `gravityAt(player)` cancels microgravity inside the ship box (`SpaceRules`, `Microgravity`).

The warp jump sequence.
1. `ShipHelmBlock.useWithoutItem` checks `ShipSystems.aboard()` (half the hull) and sends `ShipJump.status` as a `ShipHelmPayload`.
2. `ShipHelmScreen` sends `ShipJumpPayload`; `ShipJump.request` re-checks `Features.interstellar()`, distance and `blocker`.
3. `blocker` returns the first `Hold`: `JUMPING`, `PLACE`, `SYSTEMS`, `CHARGE`, `UNDISCOVERED`, `BLOCKED`. The arrival box must be all air.
4. A `Pending` entry counts down `COUNTDOWN` (100 ticks) with titles and note-block pings to the crew (players inside `box`).
5. `startWarp` re-checks, sends `WarpPayload(start=true)` to the crew and waits `WARP_LEAD` (60 ticks) while `WarpFx` stretches the stars.
6. `jump` re-checks once more (sending `WarpPayload(false)` on failure), then `transfer` copies every block with its block entity data to the target, teleports loose entities, and only then clears the source with drops suppressed.
7. `spendCharge` takes the cost from the core at the destination; `ShipVoyages.depart` or `back` records the voyage.

Costs: `JUMP_COST` is 4, `WarpCoreBlock.MAX_CHARGE` is 8, so a full core does a round trip to a nearby star. `MAGELLAN` costs 8 each way, so the core must be recharged on site with exotic matter carried aboard. Exotic matter comes from the Casimir chamber powered by the fusion reactor.

Exoplanet arrival. The ship lands at `Voyage.awayOrigin()` (x = slot * 256, y = 120, z = 0) in the destination orbit dimension, keeping its orientation. `WarpFx` plays the shockwave, tunnel (180 ticks, violet for galactic jumps), exit and the arrival banner. From the bridge, `ShipShuttlePayload` calls `launchShuttle`: a `CapsuleEntity` spawns 7 blocks off the left flank at the hangar with `startShuttle()`. Its deorbit burn goes to `ShipDestination.byOrbit(...).planet()`; on worlds with `seas()` (TRAPPIST, KEPLER) it can splash down. Liftoff ends in `returnToShip`, which puts the crew on the bridge two blocks behind the helm (`ShipJump.bridge`). An empty shuttle left in orbit is discarded after 100 ticks.

## Data and sync

Saved data
- `ShipVoyages` (`orbitalis:ship_voyages`, on the overworld data storage): per agency `home`, `out`, `away`, `slot`, `to`. Missing `to` defaults to `proxima`.
- `RingDriveBlockEntity`: `start`, `stop`, `out`. `CryobotBlockEntity`: `progress`, `done`, `agency`, `owner`. `IsruBlockEntity`: `stored`. `FusionReactorBlockEntity`: energy, tanks, `burning`, also kept on the item when broken.
- `RotorDroneEntity`: home, target, cruise height, sortie and recharge timers, owner, visited sites. `RoverEntity`: battery `charge`.
- Player persistent data `BERTH` (`RespawnRules.setPodBerth`): pod position plus agency, offset from the stern and bow direction, so `wakeUp` can find a pod after the ship jumped.

Network payloads (`core/network`, registered in `ModNetwork`)
- `ShipHelmPayload` (server to client): flat list of ints, decoded by accessors (`hullPlaced`, `charge`, `place`, `hold`, `countdown`...).
- `ShipJumpPayload`, `ShipShuttlePayload`, `ShipyardActionPayload` (client to server). The server always re-checks.
- `WarpPayload` (server to client): `start`, `out`, `galactic`, title and subtitle keys.

Client versus server
- The shipyard screen and ghosts read the world on the client; only placing goes to the server.
- Ring angle is computed on both sides from synced ticks; `RUNNING` and `RUNNING_CLIENT` keep running drives per side.
- Rover and drone animation is client-only; rover charge and drone state are synced entity data.
- `ShipyardConsoleBlock.screenOpener` is a relay replaced in `OrbitalisClient`.

## Assets and generators

- Models: `src/main/resources/assets/orbitalis/models/block/exploration/` (cryobot, ice_drill, oxygen_extractor, robotic_lander, rover, rover_wheel, rotor_drone, rotor_drone_rotor, tarantula_crystal) and `models/block/ship/` (warp_core lower/upper with `_on` variants, hibernation_pod, ring_drive, ship_helm). Simple cube blocks come from datagen into `src/generated/resources`.
- Textures: `textures/block/` (regoliths, ices, exoplanet rocks, soils, mosses and flora, rover and ship parts); sky images in `textures/particle/` (jupiter, proxima_star, proxima_b, trappist_star, trappist_1e, trappist_d/f/g, kepler_452b, tarantula_b, tarantula_nebula, milky_way, planet).
- Sounds: no dedicated warp, rover or drone sounds. `ShipJump`, `RingDriveBlockEntity` and `WarpFx` use vanilla sounds; the shuttle uses `ModSounds.UNDOCKING` and `CAPSULE_LANDING`.
- Generators in `tools/`:
  - `generate_europa.py`: Europa ice, linea ice, Jupiter sky image, Europa ship and radiation module icons, cryobot model.
  - `generate_titan.py`: Titan ice, tholin sand, Titan ship icon, methane bucket, nuclear hydrogen tank.
  - `generate_proxima.py`, `generate_trappist.py`, `generate_kepler.py`, `generate_tarantula.py`: rocks, soils, flora, star and planet sky images per exoplanet.
  - `generate_exploration.py`: robotic lander, rover body and wheel, ice drill, oxygen extractor. Run it after `generate_machine_models.py`.
  - `generate_drone.py`: drone body, rotor and icon, reusing exploration textures.
  - `generate_ship.py`: warp core, hibernation pod, ring drive, helm, reusing `generate_station.py`.
  - `generate_shipyard.py`: shipyard console, its animated screen, shipyard module icon.
  - `generate_textures.py`: Moon and Mars regolith, lunar ice. `write_machines.py`: the fusion reactor body.
  - All models are checked for overlapping faces with `tools/model_kit.py`.

## Tests and previews

Game tests in `gametest/OrbitalisGameTests.java`: `satellites` (probe and warp probe outcomes, `ProbeMissions.land`), `moon`, `mars_landing`, `titan_landing`, `europa` (cryobot reaches the ocean), `drone_sortie`, `proxima_world`, `trappist_world`, `kepler_world`, `tarantula_world`, `orbital_shipyard` (build the whole ship, spin the ring, `transfer`, `bridge`), `shuttle_stows`, `fusion_power`, `helium3_and_methane`.

Preview shots in `client/dev/WorldPreview.java` (enabled with `-Porbitalis.worldPreview=true`):
- `moon_*`, `mars_*`, `titan_*`, `europa_*` are placed relative to that world's ground: for example `moon_landscape`, `moon_craters`, `mars_landed`, `mars_bedrock`, `titan_lakes`, `titan_drone_flight`, `europa_jupiter`, plus `near_lander` and `near_rover`.
- `tm_*` shots use test-map coordinates; the prefix picks the dimension (`tm_proxima_orbit*`, `tm_proxima*`, `tm_trappist*`, `tm_kepler*`, `tm_tarantula*`, `tm_orbit*`).
- Ship and warp: `tm_orbit_shipyard`, `tm_orbit_ship_*`, `tm_helm_ready`, `tm_helm_charge`, `tm_helm_away`, `tm_orbit_jump_*`, `tm_warp_charge`, `tm_warp_shock_a`, `tm_warp_shock_b`, `tm_warp_tunnel_b`, `tm_warp_tunnel_c`, `tm_warp_exit`, `tm_warp_after`, `tm_warp_banner`, `tm_orbit_ring_helm`.
- Exoplanets: `tm_proxima_east`, `tm_proxima_flora`, `tm_proxima_shuttle_*`, `tm_trappist_island`, `tm_trappist_seabed`, `tm_kepler_plain`, `tm_tarantula_galaxy`, `tm_*_orbit_ship`, `tm_*_orbit_helm`, `tm_proxima_warp_probe`.

`core/world/TestMap.java` adds teleports to the Moon and, when interstellar is shown, to every exoplanet and orbit; `TestMap.ship` builds the full ship in the shipyard cradle with a full core.

## Gotchas

- Sky lighting follows each dimension type's `sun_angle`. A star drawn separately must sit where the game's sun is: `PlanetParticle` draws Proxima's red dwarf and TRAPPIST-1's star exactly over the vanilla sun, placed there by the dimension type so the light is daylight. The orbits and the Moon use 180 so shader packs draw a space night, and `SpaceSky` draws its own sun.
- With a shader pack active, `SpaceSky` is not drawn, so the warp shows only the flash, camera and banner.
- `WarpFx.STRETCH` must equal `ShipJump.WARP_LEAD` (both 60): the server moves the ship at the flash.
- `ShipPlan.RING_RADIUS` (5) is one less than `CRADLE` (6): the jump box excludes the cradle trusses. Widening the ring breaks `clear`.
- `transfer` removes source blocks with `UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS`, so a spinning ring drive is not halted by a jump (`preRemoveSideEffects` says so).
- `ShipJump.PENDING` is a static in-memory list: a countdown in progress is not saved.
- `linked()` and `ShipSystems.check` never force-load chunks; unloaded pieces count as missing.
- `RingSegmentBlock` counts as its original block in `ShipPlan.matches`; break the ring only after stopping it.
- Bedrock: every noise world (the Moon, Mars, Titan and the exoplanets) blends bedrock into its bottom layers through its surface rule; Europa is a flat world with one bedrock layer under 127 layers of ice. Per the CHANGELOG, only chunks never generated before get it.
- The `hide_interstellar` startup setting (`core/config/StartupConfig.java`, read by `Features.interstellar()`) hides the items in `Features.INTERSTELLAR_ITEMS` from creative, JEI, recipes, research and the guide; registrations stay. The exoplanet sample boxes are not in that list.
- The game test server does not load the mod's dimensions (comment in `proximaWorld`): world tests check zoning and plants, not the worlds themselves.
- `RoverModelBlock` and `RotorDroneModelBlock` are never placed; `TestMap` lists them as technical.
- Several comments still say "Proxima b" where any destination now applies (`ShipHelmPayload.place`, `ShipShuttlePayload`, `CapsuleEntity.startShuttle`, `returnToShip`). `BaseKitItem`'s javadoc names only the Moon and Mars, but the code also accepts Titan and Europa.

## Open work and known limits

- `WarpFx` uses the game's own sounds "for now", until the mod has its own.
- `CelestialBody` says the Moon, Mars, Titan and Europa are destinations and the other bodies "will become" destinations; today Venus, Mercury, Jupiter and Saturn only have probe missions with no dimension.
- Tarantula b has no warp probe and is reached only by ship.
- Every biome in `worldgen/biome/` has empty spawner lists: nothing spawns on these worlds, the exoplanets have flora only.
