# Space station and survival in space

## 1. What this part does

An agency launches a station core into orbit, then grows the station module by module on junction ports: each module is a kit item, previewed as a ghost and deployed fully furnished. Inside, a powered life support unit pressurizes any closed volume, and the whole station shares one power bus fed by solar panels and batteries through an eclipse cycle. Crew rest in bunks (and wake up there after death), run experiments and analyse samples in lab racks, grow crops and store cargo. Outside a pressurized room, players need a full four-piece space suit with oxygen; the same rules handle microgravity, the gravity of other worlds and Jupiter's radiation on Europa.

## 2. Where the code lives

Station, in `src/main/java/com/orbitalis/phase2/station/`:

- `StationManager.java`: station registry per agency, core deployment at the end of a flight (`onFlight`), core layout (`build`), docking positions, cargo delivery and robotic arm stowing, `stationAt` lookup.
- `ModuleType.java`: the modules (CORE, ROOM, NODE, HABITATION, LABORATORY, GREENHOUSE, CARGO, CUPOLA, AIRLOCK, POWER, SHIPYARD) with length, research, map colour and `pressurized()`.
- `StationModules.java`: module plans (`plan`, `blocked`, `attach`) and the power truss (`attachTruss`).
- `StationModuleItem.java`: kit item, also used by the `station_core` item.
- `StationPortBlock.java`: two-high junction port (extends `phase3/interstellar/TwoHighBlock`).
- `StationLayout.java`: saved plan of each station's modules.
- `StationShowcase.java`: the demo station used by the test map and previews.
- `StationFacingBlock.java` (inner panel, ceiling light), `StationTrussBlock.java`, `DockingPortBlock.java`.
- Air and doors: `StationAir.java`, `LifeSupportBlock.java`, `LifeSupportBlockEntity.java`, `AirPermeable.java`, `StationHatch.java`, `AirlockDoorBlock.java`, `AirlockDoorBlockEntity.java`, `AirlockLeafBlock.java`, `GlassDoorBlock.java`, `GlassDoorBlockEntity.java`, `GlassDoorLeafBlock.java`.
- Power: `StationPower.java` (bus, link, eclipse), `StationBatteryBlock(Entity).java`, `SolarPanelBlock(Entity).java`.
- Equipment: `CrewBunkBlock.java`, `LabRackBlock(Entity).java`, `HydroponicTrayBlock(Entity).java`, `CargoRackBlock(Entity).java`, `StationTerminalBlock.java`, `StationStatus.java` (terminal report).

Survival, in `src/main/java/com/orbitalis/phase2/survival/`:

- `SpaceRules.java`: dimension keys, gravity values, per-tick player rules (oxygen, vacuum, radiation, gravity attributes, first-walk milestones).
- `SpaceSuits.java`, `SpaceSuitItem.java`: suit pieces, oxygen capacity, armour, module install and removal.
- `SuitModule.java`, `SuitModuleItem.java`: advanced suit modules.
- `SuitWorkbenchBlock.java`, `SuitWorkbenchMenu.java`: two-block bench to fit or remove modules.
- `Microgravity.java`: swim constants, `applies()`, `pose()`.
- `RespawnRules.java`: bunk and pod wake-up, return to the Overworld.
- `SpaceClock.java`: the `orbitalis:space` world clock, paused at midnight.

Client, in `src/main/java/com/orbitalis/client/`:

- `StationSounds.java`, `SuitHud.java`, `ModuleKitPlacement.java`, `MicrogravityMotion.java`.
- `render/GlassDoorRenderer.java` (glass leaves), `render/GhostBlocks.java` (ghost drawing used by the kit preview).
- `screen/StationScreen.java` (terminal dashboard), `screen/SuitWorkbenchScreen.java`.
- Shipyard and ring ship, owned by the interstellar part: `render/ShipyardConsoleRenderer.java`, `render/RingDriveRenderer.java`, `screen/ShipyardScreen.java`.

Registration: `core/registry/ModBlocks.java` (section "Phase 2 - Stations spatiales"), `ModItems.java`, `ModBlockEntities.java`, `ModDataComponents.SUIT_MODULES`, `ModSounds.java`, `ModMenus.SUIT_WORKBENCH`; client hooks in `OrbitalisClient.java`.

## 3. How it works

### The first station

`LaunchTableBlockEntity` calls `StationManager.onFlight(server, agency, reach, launchSite, payload)` after a successful flight. Below `RocketStats.Reach.LOW_ORBIT` the payload is lost. If the agency already has a station within `DOCKING_RANGE` (96 blocks, horizontal) of the pad, the payload is delivered: with the `robotic_arm` research it is stowed in the nearest `CargoRackBlockEntity` with a free slot (24 blocks around the core, 6 up or down), otherwise it is dropped as an item at `insideOf(station)`. Any non-core module with no station to go to is lost. Otherwise the core is built at `(padX, SpaceRules.PARKING_HEIGHT, padZ)` in `SpaceRules.ORBIT`, registered for the agency, and the `first_station` milestone pays 250 points.

`StationManager.build` makes a 5x5x5 hull around a 3x3x3 room: floor, inward-facing panels, junction ports on the north, east and west faces (each between two windows), the docking port in the middle of the south face, life support in the ceiling, five connected solar panels across the roof (the middle one sits on the life support), an antenna, the terminal and a battery that starts half charged. `BaseKitItem` (phase3) reuses `build` for surface bases on the Moon and Mars.

### Growing node by node

A module only attaches to a free `StationPortBlock`, in its axis, so corridors are always straight and centred. NODE has a port at its far end and one in the middle of each flank, ROOM has one at its far end, every other module is a dead end. `StationModules.Frame` gives local coordinates: `f` along the module (0 is the shared wall), `s` across (-2 to 2), `y` up (-2 floor, 2 ceiling, passage at -1 and 0). `ModuleType.length()` counts the shared wall.

Deploying: `StationModuleItem.useOn` checks the module's research (skipped in creative), then calls `StationModules.attach`. That checks every footprint cell with `blocked()`, fills holes in the shared wall with hull, places every `plan()` cell, opens the port into a two-high passage, places two closed airlock doors for AIRLOCK, and records the module with `StationLayout.add`. `special()` furnishes each type: four bunks, cargo racks and a terminal for HABITATION, eight lab racks and a terminal for LABORATORY, eight trays under LED rows for GREENHOUSE, racks for CARGO, glass for CUPOLA, a suit locker in the AIRLOCK, the control room for SHIPYARD.

POWER is not pressurized. `attachTruss(level, wall, face)` builds outward from a hull wall clicked from inside (the item passes the opposite of the clicked face): a 5-block truss, a battery at its foot and two wings of four solar panels. Vertical faces are refused.

The ghost: `ModuleKitPlacement` (client) watches for a pressurized, non-core kit in hand aimed at a port, caches the plan, draws the module in detail and a shipyard cradle as a silhouette through `GhostBlocks.submitFocused`, and every 40 ticks shows an overlay line from `StationModules.blocked()` or "ready to deploy".

### Air and sealed rooms

`LifeSupportBlockEntity.serverTick` runs every 40 ticks. It takes `consumption() * 40` FE at once from its own 60,000 FE store or from the bus; consumption is 20 FE/t minus 2 per planted tray in its volume (at most 14 saved). With power it calls `StationAir.scan`, a flood fill from the generator's six neighbours. A cell is open if its block implements `AirPermeable` (tray, truss), is an open station hatch, an OPEN airlock door, or has an empty collision shape. Over `MAX_VOLUME` (4,000 cells) or 128 blocks away (Manhattan) the volume counts as leaking. The result goes to `StationAir.setRoom` and the `ACTIVE` block state; status is NO_POWER, LEAK or PRESSURIZED. `StationAir.isBreathable(level, pos)` answers whether any registered volume contains the cell.

### Doors

`AirlockDoorBlock` has phases CLOSED, CYCLING, OPEN, CLOSING and a hatch `STEP` from 0 to 3. A right-click on a closed door is refused while `interlocked()` finds another airlock door on the same axis, within 6 blocks and 2 up or down, that is not CLOSED. Otherwise it cycles for 40 ticks (air puffs, `AIRLOCK_CYCLE` sound), turns OPEN and the hatch rises one step every 3 ticks. A right-click on an open door, even in the empty opening (its aim shape covers it), starts CLOSING; the hatch goes back up if a player stands in the doorway. Doors never move on their own.

`StationHatch` is a vanilla `DoorBlock` with its own `BlockSetType`, placed in the shipyard's far wall. `GlassDoorBlock` is a 2x2 sliding door opened by click or redstone; its origin is the lower-left cell, `GlassDoorBlockEntity` animates the slide on the client and `GlassDoorRenderer` draws the leaves. No module plan uses it.

### Power and eclipse

`StationPower.bus(station)` keeps one `Bus` per core centre: a 4,000 FE wiring buffer plus every `StationBatteryBlockEntity` that attaches itself each tick. Solar elements first push to the energy capabilities touching their array, then `offer()` the rest to the bus. Consumers (life support, lab rack, tray) spend their own `MachineEnergyStorage` first, then `draw()` the exact amount or nothing. `StationPower.Link` caches the station lookup for 100 ticks and falls back to `ShipVoyages.awayAt` for an interstellar ship away from home. An orbit lasts 6,000 ticks, 36% of it in shadow, where `sunlit()` is false. Solar output per tier (ground / orbit, FE/t): basic 20/80, advanced 50/200, perovskite 125/500, quantum 300/1200, plus 25% inside a 2x2 group; arrays merge up to 6x3.

### Terminal

A right-click on `StationTerminalBlock` calls `StationStatus.send(..., open = true)`, which builds a `StationStatusPayload` for `StationScreen`. The open screen sends a `StationRequestPayload` every second; `StationStatus.request` checks the block and an 8-block distance. `collect()` walks block entities in loaded chunks belonging to the station, the `StationLayout` plan, bunks in module volumes, players in range, capsules in ORBIT phase and bus figures.

### Bunks and respawn

Right-clicking a `CrewBunkBlock` calls `RespawnRules.setBerth` (player persistent data `orbitalis_berth`: dimension and lower-half position) and gives Regeneration for 200 ticks if hurt. On `PlayerRespawnPositionEvent`, `wakeUp()` checks the block is still the lower half of a bunk or a hibernation pod, scans air from it, requires the cell in front to be in the volume and a `LIFE_SUPPORT` block to border it, seeds `StationAir.setRoom`, then respawns the player in front of the bunk. Otherwise the berth is forgotten with a message. Pods (`setPodBerth`, called by `HibernationPodBlock`) also store the agency, the offset from the ship origin and its facing, so the pod is found again after a jump. Without a berth, a death in an `isSpaceWorld` dimension, or a spawn point there, sends the player to their last Overworld spawn (`orbitalis_home_spawn`, recorded by `onSetSpawn`; an Overworld bed also clears the berth).

### Labs, greenhouse, cargo

`LabRackBlockEntity` checks every 20 ticks: NOT_IN_ORBIT, NO_AIR (cell in front), NO_POWER (40 FE/t) or RUNNING. An experiment lasts one orbit (6,000 ticks) and gives 1 point to the station's agency (`StationManager.agencyOf`), plus 50 for the `first_experiment` milestone. A `SampleItem` given with `useItemOn` is analysed in 1,200 ticks alongside: `orbitalPoints` pays 150% of the ground value and completes the body's milestone; players within 24 blocks are told. A broken rack drops its sample.

`HydroponicTrayBlock` grows wheat, carrot, potato or beetroot through ages 0 to 3 (900 ticks per stage, 8 FE/t); right-click harvests and replants, sneak with an empty hand uproots. `CargoRackBlockEntity` is a 27-slot chest with comparator output. `phase1/satellite/Observatory` counts cupolas through `StationLayout.count`.

### Shipyard link

SHIPYARD (research `orbital_shipyard`) builds a control room: cupola glass at the far wall, `SHIPYARD_CONSOLE` facing the room, a `STATION_HATCH` at `ShipPlan.DOOR_S` towards the ship's collar, and the cradle trusses and rib lights from `ShipPlan.cradle()` and `RIBS`; `ShipPlan.bay()` must be free too. The ship itself is documented in `docs/exploration-and-interstellar.md`. Inside a spinning ring ship, `RingDriveBlockEntity.gravityAt(player)` turns microgravity off.

### Suits and modules

A suit is four pieces (`SpaceSuits.PIECES`: head, chest, legs, feet), orange (`space_*`, `spacesuit`) or white advanced (`advanced_*`). Oxygen is the chest's durability: `SpaceRules.oxygen()` is max damage minus damage; 600 s for orange, 900 s for white, +600 s with OXYGEN_TANK (`SpaceSuits.refresh` rewrites `MAX_DAMAGE` and attributes). Pieces use `Equippable` with `setDamageOnHurt(false)`, and helmets put a visor overlay on the camera.

Modules (advanced pieces only, once per piece): MAP, SENSOR, UPLINK on the helmet; OXYGEN_TANK, THRUSTERS, RADIATION_SHIELD on the chest; SHOCK_ABSORBERS on the legs. They are stored, in install order, in the `SUIT_MODULES` data component. Install with `SuitModuleItem.use` (worn piece, else the piece in the other hand) or a workbench button (id = module ordinal, ordinal + `REMOVE` (16) to remove); sneak-use a white piece to pop the last module. Effects: THRUSTERS multiply swim push by 1.8 in `MicrogravityMotion`; SENSOR and MAP add `SuitHud` panels; UPLINK lets the atlas key send `UplinkOpenPayload` to `core/atlas/AtlasAccess.openByUplink`; SHOCK_ABSORBERS add 6 blocks of safe fall and halve fall damage; RADIATION_SHIELD protects on Europa.

### Hazards

`SpaceRules.onPlayerTick` (server) applies gravity every tick, then every 20 ticks:

- outdoors means any vacuum or unbreathable world; sheltered means riding a `CapsuleEntity` or a breathable cell at eye level;
- it sends `SuitStatusPayload(!outdoors || sheltered)`;
- on a breathable world the suit refills 20 s per second, when sheltered 10 s per second;
- creative and spectator players stop here;
- on Europa without RADIATION_SHIELD: 1.5 magic damage per second;
- with all four pieces and oxygen left: 1 s used, a warning every 10 s below one minute, first-walk milestone for the world;
- otherwise a warning and 4 damage of type `orbitalis:vacuum`.

Microgravity (orbit dimensions, outside a spinning ring): the server adds `CREATIVE_FLIGHT` +1 and zeroes `GRAVITY`, forces `flying` off and sets the pose from `Microgravity.pose`. `MicrogravityMotion` (client) adds swim push along the view and jump/sneak lift before the tick, then 0.95 drag and a 0.35 vertical clamp after it. Other worlds get a `low_gravity` modifier on `GRAVITY` (share - 1) and `SAFE_FALL_DISTANCE` (3 / share - 3); shares are in `SpaceRules.gravityOf`.

`SuitHud` draws when a suit helmet is worn in first person outside a capsule: the life panel (oxygen gauge, 29.6 kPa when sealed, seal state), the sensor panel and a 12-block proximity map. `StationSounds` plays each active generator's hum (hooked through `LifeSupportBlock.hum`) and an ambient loop in pressurized rooms.

## 4. Data and sync

Saved data, in the Overworld's data storage:

- `StationManager.Data` (`orbitalis:stations`): agency key to list of core centres.
- `StationLayout.Data` (`orbitalis:station_layout`): core centre (as `asLong` string) to list of `Module(type, min, max)`.

Memory only, rebuilt by ticking: `StationAir.ROOMS`, `StationPower.BUSES` (cleared on server stop) with their wiring buffers, `Link` caches.

Block entity NBT: life support, battery, solar panel (`energy`); lab rack (`energy`, `progress`, `experiments`, `sample`, `analysis`); tray (`energy`, `progress`); airlock door (`cycle`, `held`); cargo rack (items or loot table). Powered blocks also keep their energy on the dropped item. Player persistent data holds `orbitalis_berth` and `orbitalis_home_spawn`.

Payloads, in `src/main/java/com/orbitalis/core/network/`, registered in `ModNetwork.java`: `StationStatusPayload` (server to client), `StationRequestPayload` (client to server), `SuitStatusPayload` (server to client, every second), `UplinkOpenPayload` (client to server), and `ShipyardActionPayload` for the shipyard console. Client handlers are in `OrbitalisClient.java`.

All rules run on the server. The client owns swim motion, ghosts, HUD, sounds and the glass door slide.

## 5. Assets and generators

- `tools/generate_station.py`: models and textures for panels, floor, light, truss, hatch, cupola window, terminal, bunk, lab rack, trays per crop and stage, cargo rack, battery (0 to 4 bars), life support (on and off), airlock door (per half, step and LED), airlock and glass door leaves, glass door, suit workbench; kit, airlock door, glass door and bunk icons. Run it after `generate_machine_models.py`.
- `tools/generate_station_port.py`: port textures, models and icon, node kit icon.
- `tools/generate_shipyard.py`: shipyard console, its animated screen, shipyard kit icon.
- `tools/generate_textures.py`: `station_hull` and `station_window`; `tools/generate_machine_models.py`: docking port.
- `tools/write_solar_panels.py`: the only writer of the four solar tiers.
- `tools/generate_spacesuits.py`: worn textures, piece icons, six module icons, visors; the radiation shield icon comes from `tools/generate_europa.py`.
- `tools/generate_sounds.py`: airlock cycle and hatch sounds, docking, undocking, `life_support_hum`, `station_ambient` (both made seamless loops), from `tools/sounds/orbitalis sound/station/`.

Models live in `src/main/resources/assets/orbitalis/models/block/station/`; blockstates come from `datagen/OrbitalisModelProvider.java`. Suit assets: `assets/orbitalis/equipment/spacesuit.json` and `advanced_spacesuit.json`, `textures/misc/suit_visor.png` and `advanced_suit_visor.png`. Vacuum damage: `src/main/resources/data/orbitalis/damage_type/vacuum.json`. English and French strings (`station.orbitalis.*`, `suit.orbitalis.*`, `space.orbitalis.*`) come from `datagen/lang/EnUsLanguageProvider.java` and `FrFrLanguageProvider.java`; other locales are kept in `src/main/resources/assets/orbitalis/lang/`.

## 6. Tests and previews

Game tests in `src/main/java/com/orbitalis/gametest/OrbitalisGameTests.java`:

- `space_rules`: oxygen bounds, white suit and tank capacity, module rules, `removeLast`, shock absorbers, workbench removal, four pieces to seal.
- `station_air`: core layout, no air without power, 27-cell room, leak and repair, `expand` only on a port, 56 cells after a ROOM.
- `station_modules`: lab and airlock attached (66 and 85 cells), plant saving, airlock interlock and empty collision when open, cupola count, battery.
- `station_roles`: bunk wake-up and loss after a breach, one sample per rack, 150% analysis, sample dropped on break.
- `solar_array`, `solar_groups`, `docking`, `europa`, `orbital_shipyard`.

The test server only has the Overworld, so orbit-only behaviour (floating, experiments running) is checked with previews.

Previews in `src/main/java/com/orbitalis/client/dev/WorldPreview.java`; names starting with `orbit_` are shot in orbit, `tm_` on the test map. Relevant shots: `air_generator`, `terminal_close`, `door_aim`, `docking_port`, `station_blocks_a`, `station_blocks_b`, `doors_a` to `doors_c`, `near_airlock_open_side`, `station_wall`, `station_wall_close`, `orbit_station`, `orbit_station_inside`, `orbit_expanded`, `orbit_station_full`, `orbit_station_west`, `orbit_station_below`, `orbit_core_inside`, `orbit_node_inside`, `orbit_lab_inside`, `orbit_lab_rack`, `orbit_hab_inside`, `orbit_hab_bunk`, `orbit_greenhouse_inside`, `orbit_cupola_inside`, `orbit_airlock_*` (inside, cycling, sliding, open, outside, interlock, closing, closed_again), `orbit_float`, `orbit_float_check`, `orbit_float_after`, `orbit_terminal_screen`, `orbit_terminal_closed`, `suits_display`, `suits_back`, `suits_three_quarter`, `suits_close`, `suit_hud_orange`, `suit_hud_white`, `orbit_suit_hud_inside`, `orbit_suit_hud_eva`, `orbit_suit_hud_turn`, `bench_screen`, `bench_screen_closed`, `uplink_refused`, `uplink_atlas`, `uplink_closed`, `tm_suits`, `tm_station`, `tm_orbit_node`, `tm_orbit_core_wall`, `tm_orbit_port_kit`, `tm_orbit_port_ghost`, `tm_orbit_port_ghost_lab`, `tm_orbit_lab_sample`, `tm_orbit_port_done`, `tm_orbit_shipyard`, `tm_orbit_yard_room`, `tm_orbit_air`, `tm_orbit_air_on`. `ModuleKitPlacement.force(port, type)` draws a ghost without a kit in hand for these shots.

The test map (`core/world/TestMap.java`, `station()`) builds the core at (0, 100, 0) in orbit, rebuilds its layout, runs `StationShowcase.build` (shipyard only when `Features.interstellar()`) and finishes the ship.

## 7. Gotchas

- A station is identified by its core centre. `stationAt` returns the nearest core within 64 blocks on each axis, whatever the agency, and only in orbit dimensions: surface bases get no bus and no `StationLayout` entries.
- `plan()` lists the module cells first (`moduleCells(type)` of them), then the shipyard cradle. `ModuleKitPlacement` relies on that order.
- The two port halves are set with `UPDATE_CLIENTS` only, and the passage is opened with `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`, so one half never deletes or drops the other. Keep that when touching `attach` or `build`.
- The `station_core` item is `ModuleType.ROOM`; CORE exists only for the layout and for stations saved before the layout existed.
- Air treats any block with a collision shape as a wall, even a slab or a thin pane. The generator scans from all six neighbours, so its outer face must be blocked (the core puts a solar panel on it). A CYCLING or CLOSING airlock door is already airtight.
- `StationAir.ROOMS` is not saved and is not cleared on server stop; entries go away in `LifeSupportBlockEntity.setRemoved`. The bus wiring buffer is lost on restart; battery charge is not.
- `wakeUp()` checks that a life support block borders the bunk's closed room, not that it has power, and seeds the room as breathable until the generator's next scan.
- `AirlockDoorBlockEntity.held` is set by `toggle()`/`hold()` but `serverTick` no longer reads it, since doors never close by themselves.
- `AirlockLeafBlock` is registered with a model, but no renderer draws it: the hatch is one block model per step. The `ModBlocks` and `ModItems` comments about two sliding leaves are out of date.
- Several comments still speak of three suit pieces (`SpaceRules` class doc, `SpaceSuitItem`, `ModItems`); the code needs four.
- `SuitStatusPayload` goes to every player every second, helmet or not, despite its javadoc: `StationSounds` uses it for the ambient loop. `SuitHud` falls back to the world's rules after 3 seconds without news.
- Microgravity grants `CREATIVE_FLIGHT` but forces `flying` off, so servers do not kick a player who touches nothing. Do not let players actually fly there.
- `RespawnRules.isSpaceWorld` lists orbit, Moon, Mars, Titan and Europa only; deaths on the interstellar worlds follow the normal respawn rules unless a berth applies.

## 8. Open work and known limits

Nothing is marked TODO in this part. Limits stated by the code or its comments:

- Temperature is only displayed: `SuitHud.drawEnvironment` uses fixed values per world, and no server rule reads it, although the survival `package-info.java` lists temperature.
- A station saved before `StationLayout` existed gets only its core on the plan; older modules do not appear on the terminal map.
- A pressurized volume over 4,000 cells, or reaching more than 128 blocks from its generator, reads as a leak.
- A lab rack on a station with no agency finishes its analysis and holds it until an agency can receive it.
- A module kit launched with no station above the pad is lost.
