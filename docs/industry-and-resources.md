# Industry, propellants, energy and satellites

## 1. What this part does

This part covers everything a player builds on the ground before a launch. Machines turn ores and water into metal plates and rocket propellants, cables and pipes move energy and fluids between blocks, accumulators store power, a drilling derrick mines large areas, and tanks feed the launch pad. Satellites launched by rockets belong to the player's agency: they earn research points, give weather forecasts, relay data, map ores and power the observatory that discovers new worlds.

All code paths below are relative to `src/main/java/com/orbitalis/` unless they start with `src/` or `tools/`.

## 2. Where the code lives

Energy core
- `core/energy/MachineEnergyStorage.java`: FE store built on NeoForge's `SimpleEnergyHandler`; `generate`/`consume` ignore the external rate limits, `storeIn`/`restoreFrom` keep energy on the dropped item.
- `core/energy/KeepEnergyRecipe.java`: shaped recipe that sums `STORED_ENERGY` from the ingredients into the result (accumulator upgrades).
- `core/registry/ModFluids.java`: all mod fluids, their gauge colours, `isCryogenic` and `boilsOff`.

Conduits (`phase1/conduit/`)
- `ConduitBlock.java`: shared block for energy cable, liquid pipe, gas pipe and data cable; inner classes `Cable` (glow) and `Pipe` (content, pull mode, colour).
- `ConduitNetwork.java`: breadth-first search of connected conduits, cached per level, plus the glow/content animation tick.
- `CableEnergyHandler.java`: energy capability of a cable; splits what it receives fairly between all endpoints.
- `PipeFluidHandler.java`: fluid capability of a pipe; fills endpoints in order.
- `PipeBlockEntity.java`, `PipeColor.java`: pipe colour, stored in a block entity rather than the block state.
- `DataLink.java`: the `orbitalis:data` block capability that data cables connect to.

Machines (`phase1/machines/`)
- `MachineBlock.java`: common block (facing, `LIT`, menu opening, bucket use, client particles in `animateTick`, optional research gate via `research(nodeId)`).
- `MachineBlockEntity.java`: base class with energy, inventory, upgrade slot, overclock speed, `baseData` sync and implicit components.
- `MachineMenu.java`: base menu (shared sync slots, upgrade slot, speed buttons, shift-click).
- `MachineInventory.java`, `AutomationView.java`: item handler with insert filter, and the view other blocks see (extraction limited to output slots).
- `MachineDrops.java`: machines keep their contents on the item; creative-mode drop when non-empty.
- `OverclockModuleItem.java`: x2, x4, x8 modules and the `Setting` record kept on the item.
- `CombustionGeneratorBlockEntity.java` + `CombustionGeneratorMenu.java`: burns furnace fuel, 20 FE/t.
- `ProcessingMachineBlockEntity.java` + `ProcessingMachineMenu.java`: item recipes (arc foundry, rolling mill, Casimir chamber).
- `FurnaceMachineBlockEntity.java`: induction furnace and melting furnace (vanilla smelting recipes, reuses `ProcessingMachineMenu`).
- `recipe/MachineRecipe.java`, `MachineRecipeInput.java`, `MachineRecipeLookup.java`, `MachineRecipeSync.java`: item recipe type, client/server recipe lookup and recipe sync to clients.

Fluids and propellants (`phase1/fuel/`)
- `FluidMachineBlockEntity.java` + `FluidMachineMenu.java`: one class for every fluid machine; 3 tanks (0 input, 1 and 2 outputs), purge modes.
- `FluidMachineLayout.java`: what each fluid machine takes and makes (`ELECTROLYZER`, `CRYOGENIC_LIQUEFIER`, `REFINERY`, `SABATIER_REACTOR`, `HELIUM3_EXTRACTOR`).
- `MachineTanks.java`: multi-tank fluid handler in mB with insert filter and automation view.
- `recipe/FluidRecipe.java`, `recipe/FluidRecipeInput.java`: fluid recipe type (optional item, optional fluid, 1 or 2 fluid outputs).
- `CryogenicTankBlockEntity.java` + `CryogenicTankMenu.java`: 32,000 mB single-fluid tank that cools cryogenic propellants with power.
- `FluidTankBlock.java`, `FluidTankBlockEntity.java`, `FluidTankStructure.java`: modular tank (up to 3x3x12) and its assemble/dissolve logic.
- `WaterPumpBlock.java`, `WaterPumpBlockEntity.java`: pump over a body of water.
- `PadFeed.java`: pushes tank contents into launch-pad fuel ports, directly or through pipes.

Power (`phase1/power/`)
- `AccumulatorBlock.java` (with `Tier`), `AccumulatorBlockEntity.java`, `AccumulatorMenu.java`: four tiers of energy storage with a charge/discharge setting.

Quarry (`phase1/quarry/`)
- `DerrickBlock.java`, `DerrickBlockEntity.java`: the drilling derrick controller and all its work.
- `DerrickPlan.java`: tower layout, levels, reach and depth.
- `DrillTowerBlock.java`: base and mast blocks, with assembled looks (`Part`, `TOP`).
- `QuarryKinds.java`: ore kinds used by filters, cores and maps.
- `DerrickMenu.java`: 18 output slots, replacement slot, gauges.

Satellites (`phase1/satellite/`)
- `SatelliteType.java`, `Orbit.java`, `Satellite.java`: satellite kinds, working orbits, one satellite record.
- `AgencySatellites.java`: pure logic for one agency's fleet and observatory state (no world access).
- `SatelliteSavedData.java`: saved data, keyed by agency.
- `SatelliteManager.java`: server side (deployment after a flight, data collection, relay tick, tracking station status, prospecting, command handling).
- `Observatory.java`, `CelestialBody.java`: observation windows, discovery and the catalogue of bodies.
- `ProspectOre.java`: ores recognised from orbit.
- `TrackingStationBlock.java`: the tracking station workstation.
- `MissionTabletItem.java`: hand-held atlas, needs a communication relay.
- `SatelliteCommand.java`: `/orbitalis satellites deploy|list|clear`.

Registration
- `core/registry/ModBlockEntities.java#registerCapabilities`: every energy, fluid, item and data capability for these blocks.
- `core/registry/ModBlocks.java`, `ModMenus.java`, `ModRecipes.java`, `ModDataComponents.java`.
- Recipes are generated by `datagen/OrbitalisRecipeProvider.java` (`buildFuels()` for fluid recipes) into `src/generated/resources/data/orbitalis/recipe/`.

Screens (`client/screen/`, registered in `OrbitalisClient.java`)
- `MachineScreen` is the base for `CombustionGeneratorScreen` (combustion generator), `ProcessingMachineScreen` (arc foundry, rolling mill, Casimir chamber, both electric furnaces), `FluidMachineScreen` (all five fluid machines) and `CryogenicTankScreen` (cryogenic tank). `FluidGauge` draws fluid bars in them.
- `AccumulatorScreen`: accumulators. `DerrickScreen`: derrick.
- `TrackingStationScreen` and `ObservatoryScreen`: opened from the tracking station by payloads, not by a menu.

## 3. How it works

Production chain
- Metals: `ARC_FOUNDRY` alloys (iron + coal into steel, aluminium + lithium into Al-Li), `ROLLING_MILL` turns ingots into plates, `INDUCTION_FURNACE` smelts anything twice as fast, `MELTING_FURNACE` doubles ore output (ores only, research `ore_refining`).
- Water comes from a `WaterPumpBlockEntity` (needs 8 touching water sources below it, 50 mB/t, 10 FE/t) or from the electrolyzer's own intake (`hasWaterIntake`, 100 mB/t next to a water source).
- `ELECTROLYZER`: 100 mB water into 200 mB hydrogen + 100 mB oxygen.
- `CRYOGENIC_LIQUEFIER`: 100 mB of gas into 50 mB of liquid (LOX, LH2, liquid methane).
- `REFINERY`: one coal into 250 mB RP-1.
- `SABATIER_REACTOR`: coal + 800 mB hydrogen into 400 mB methane + 200 mB water. On Mars, `carbonFromAir()` feeds the recipe a virtual charcoal and never consumes the coal slot.
- `HELIUM3_EXTRACTOR`: moon regolith (10 mB) or ilmenite ore (40 mB) into helium-3, plus 50 mB hydrogen.
- Products go to a `CryogenicTankBlockEntity` or a modular tank, and from there `PadFeed.feed` sends them to `FUEL_PORT` blocks at the launch pad (100 mB/t), touching the tank or reachable through a pipe network. Tanks never feed other machines this way.

Fluid machine tick (`FluidMachineBlockEntity.serverTick`): optional water intake, recipe lookup only when `inputsChanged`, then craft if `canOutput` and the overclocked energy is available, then `pushOutputs` and `purge`. One-output machines push through every face; two-output machines push tank 1 out of `facing.getClockWise()` and tank 2 out of the counter-clockwise side, so the two gases never mix. Each output can be set to purge `OFF`, `HALF` or `FULL` (250 mB/t vented with cloud particles), because a full output stalls the machine even if the other has room.

Fluids and units
- Amounts are in mB (1000 mB = one bucket). Machine tanks hold 8,000 mB, cryogenic tank 32,000 mB, modular tank 16,000 mB per block, derrick coolant 16,000 mB.
- Fluids: `HYDROGEN`, `OXYGEN`, `LIQUID_HYDROGEN` (20 K), `LIQUID_OXYGEN` (90 K), `RP1`, `HELIUM_3`, `METHANE`, `LIQUID_METHANE` (111 K). Below 150 K a fluid is cryogenic and boils off unless cooled, except on Titan for fluids at or above 94 K. Liquid methane is the only placeable fluid (Titan lakes, bucket) and vaporises when poured anywhere else.
- Cryogenic tank: stable for non-cryogenic fluids, otherwise spends `COOLING_PER_TICK` (10 FE/t) or loses 1 mB every 4 ticks. Modular tanks are never cooled and lose 1 mB per block every 8 ticks.

Modular tank: touching blocks merge into square-based boxes up to 3x3x12. `FluidTankStructure.reform` dissolves every touching tank into per-block shares, then regroups from the lowest north-west corner, largest box first; tanks with different fluids stay separate. Only the master (lowest north-west block) holds the fluid; every block's capability returns the master's storage. A broken block takes its share on the item (`FLUID_CONTENT`). Tanks push nothing by themselves: empty them with a pipe in pull mode or a bucket.

Conduits
- Conduits store nothing. A block pushes into a conduit's capability, and the handler walks `ConduitNetwork.endpoints` and delivers directly. Cables share equally in two passes; pipes fill endpoints in order and skip endpoints touched by a pulling pipe.
- Gas pipes take only hydrogen and oxygen; liquid pipes take every other fluid (`ConduitBlock.accepts`). Pipes of two different colours do not connect; uncoloured pipes connect to all. A pipe placed against a fuel port takes the colour of its propellant (`PipeColor.forPort`).
- Sneak + right-click with an empty hand toggles `PULL`: every 10 ticks the pipe pulls 1,000 mB per connected machine and sends it to the rest of the network. Standing right-click cycles the colour.
- Glow: `markActive` lights a network; `onLevelTick` steps `GLOW` or `CONTENT` every 4 ticks, staying lit 40 ticks after the last transfer.

Energy flow
- Machines only receive (`maxExtract` 0). Sources push: `CombustionGeneratorBlockEntity.distributeEnergy` splits fairly among neighbours, solar panels (`phase2/station`) and the fusion reactor (`phase3/propulsion`) push too.
- Accumulators: `Tier` sets capacity and rate (BASIC 1M FE at 1,000 FE/t up to QUANTUM 64M FE at 64,000 FE/t). In `CHARGE` mode every face only accepts; in `DISCHARGE` mode every face only gives, and `serverTick` pushes round-robin starting from a different face each tick, refusing its own energy while `pushing`. `CHARGE` (0 to 5) drives the front gauge model. Crafting the next tier with a charged accumulator keeps the energy through `KeepEnergyRecipe`.

Overclock modules: machines with `supportsOverclock()` (processing machines, electric furnaces, fluid machines) get one upgrade slot. Speed is a power of two up to the module's cap, chosen on screen (button id `SPEED_BUTTON + speed`). N times faster costs N squared energy (`overclockEnergy`) and the accepted input rate is raised to 400 x N squared FE/t (`applyOverclock`). The module and speed survive breaking the block (`OVERCLOCK` component).

Derrick
- The controller sits in the middle of the front edge of a 3x3 base of `DRILL_BASE`, with 2 to 8 full 3x3 levels of `DRILL_MAST` above. `DerrickPlan.maxSide(levels)` = 4 x levels + 1, `depth(levels)` from 32 blocks to the world bottom. Missing pieces render as ghosts (`client/render/DerrickRenderer`).
- `dig` mines the area ahead layer by layer with a scan budget of 512 cells per tick. Mode `MODE_ORES` takes only filtered `QuarryKinds`; `MODE_ALL` takes everything except fluids, unbreakable blocks and blocks with a block entity. Costs: 40 FE/t running, 400 FE per block, 300 more with replacement. Each block adds heat; water cools the head; at 1000 it stops until heat drops to 600.
- Optional replacement puts back the block in the replacement slot (refilled from the output), or the local rock (`filler`).
- Coring (`CORE_ENERGY` 20,000 FE, 200 ticks) lists ore kinds per 16-block band and gives research points for the first find of each kind per dimension (double for rare kinds).
- Loot goes to 18 slots and every 10 ticks into inventories touching the controller or the base. Base blocks expose the derrick's energy and coolant (`ownerOfBase`).
- Observation satellites of the player's agency produce the vein map in the screen (`survey`).

Satellites and what they unlock
- `SatelliteManager.onFlight` is called by `LaunchTableBlockEntity` when a flight carrying a satellite ends; the satellite is lost if `Orbit.isReachedBy(reach)` fails. First of each type and the first 4-satellite navigation constellation give research rewards. Researching `rtg` doubles lifetime for satellites launched afterwards.
- Satellites produce `pointsPerDay` into a 3-day buffer (`BUFFER_DAYS`). Players download at a tracking station with sky view, or a communication satellite relays automatically every 200 ticks.
- Unlocks elsewhere: weather satellite gives `forecast` (launch console, atlas); a communication satellite is required by the mission tablet (`core/atlas/AtlasAccess`) and relays the launch console (`phase1/spaceport/LaunchConsoleBlock`); observation satellites set the atlas known radius, the tracking station prospect map (5 to 9 chunks square) and the derrick map; navigation count feeds the atlas; discovered bodies gate probe missions and interstellar jumps.
- Prospecting and the observatory also require the `tracking_stations` research (or creative mode).

Observatory: from the tracking station, the player points the agency's instruments at a listed `CelestialBody` (listed when its `prerequisite` is discovered). Every 20 ticks `Observatory.tick` adds power x 20 progress while the body is inside its `window` (based on the overworld clock). Power = telescopes x 3 + observation satellites + up to 2 station cupolas; deep-sky bodies count telescopes only. At `effort` the body is discovered; receiving its image (sky view or relay) adds `reward` points and the catalogue entry.

## 4. Data and sync

- Block entities save with `saveAdditional`/`loadAdditional`. Machines, pump, accumulators, derrick and tanks also move their contents onto the dropped item through `collectImplicitComponents`/`applyImplicitComponents`, using `STORED_ENERGY`, `MACHINE_FLUIDS`, `FLUID_CONTENT`, `OVERCLOCK` and vanilla `CONTAINER`.
- Satellites: `SatelliteSavedData` (id `orbitalis:satellites`) in the overworld data storage, map of agency key to `AgencySatellites` (satellites, launch counter, discovered and imaged bodies, current target, progress).
- Menus sync through `ContainerData`. The first `MachineMenu.BASE_DATA_COUNT` (5) slots are energy and capacity split into 16-bit halves, then the working flag. Fluid menus send fluid registry id and amount per tank. Client menus are built in `fromNetwork` from the block position (and layout or input count written by `writeMenuData`).
- Button clicks use `clickMenuButton`: purge buttons in `FluidMachineMenu`, speed buttons in `MachineMenu`, mode 0/1 in `AccumulatorMenu`.
- Payloads in `core/network/` (registered in `ModNetwork`, client handlers in `OrbitalisClient.registerPayloadHandlers`):
  - `DerrickCommandPayload` (client to server, `ACTION_*` + argument, ignored beyond 64 blocks) and `DerrickStatusPayload` (server to client, full settings, map and core result).
  - `SatelliteCommandPayload` (REFRESH, DOWNLOAD, PROSPECT, OBSERVATORY, OBSERVE + body ordinal, RECEIVE + body ordinal; player must be within 8 blocks).
  - `SatelliteStatusPayload` (opens or refreshes `TrackingStationScreen`), `ProspectPayload`, `ObservatoryPayload`.
- Modular tanks, pipes and the derrick sync to clients with block-entity update packets (`getUpdateTag`). Tank level updates are throttled to every 5 ticks.
- `MachineRecipeSync` sends machine recipes to clients on datapack sync so JEI and client slot filters can see them.
- Everything that changes state runs on the server; client code only renders, plays particles (`MachineBlock.animateTick`) and draws screens.

## 5. Assets and generators

Models and textures are written by Python scripts in `tools/` (run with `python tools/<script>.py`). Check file dates before re-running one: generated assets are sometimes edited by hand.
- `write_machines.py`: the only script that writes the shared machine body and every machine's side, top, front and animated front textures, the `_on` models, the water pump and the drill tower pieces (`write_drill_tower`). It imports `generate_machine_models.py` as a drawing library.
- `generate_machine_models.py`: shared drawing helpers and common textures (`machine_metal`, `machine_back`, `machine_base`...) plus some single models (parachute, docking port, lander). Running it rewrites `machine_back` and `machine_base`, so run `write_machines.py` after it.
- `generate_tank_models.py`: modular tank pieces (walls, floor, lid, corners) and creative tanks; run after `generate_machine_models.py`.
- `generate_conduit_models.py`: cable, liquid pipe, gas pipe and data cable models; tintable grey textures used by `PipeColor.tint`.
- `write_accumulators.py`: four accumulator tiers, one model per charge level 0 to 5.
- `write_fuel_ports.py`: only the launch-pad fuel port models (shared with `generate_launch_pad.py`).
- `write_solar_panels.py`: solar panels of the four generations (code in `phase2/station`).
- `tools/model_kit.py` provides `check_overlaps`, used to keep zero overlapping faces.
- Machine GUI textures in `src/main/resources/assets/orbitalis/textures/gui/` (one per fluid machine layout id, `combustion_generator`, `cryogenic_tank`, `processing_machine_1`, `processing_machine_2`) were repainted by hand to a dark palette and have no generator. `MachineScreen` draws with the same palette constants.
- Client renderers: `client/render/FluidTankRenderer` (tank contents, master block only), `DerrickRenderer` (ghost blocks and area preview), `TankParticles` (break particles in the fluid's colour).

## 6. Tests and previews

Game tests in `gametest/OrbitalisGameTests.java` that cover this part: `machines_process_items`, `machine_slot_rules`, `fuel_production_chain`, `refinery_makes_rp1`, `helium3_and_methane`, `cryogenic_storage`, `water_pump`, `tanks_keep_contents`, `machines_keep_energy`, `machines_keep_contents`, `fluid_purge`, `overclock`, `electric_furnaces`, `accumulator`, `drill_derrick`, `cables_carry_energy`, `pipes_carry_fluids`, `pipe_kinds`, `pipe_colors`, `pipe_extraction`, `conduits_glow`, `modular_tank`, `tank_feeds_rocket`, `fuelling`, `creative_sources`, `satellites`. Observatory checks sit inside `flight_physics` and `station_modules`.

Preview shots in `client/dev/WorldPreview.java` (pick them with `-Porbitalis.previewOnly=name,prefix_*`): `machines_a` to `machines_d`, `machines_tops`, `machines_front`, `machines_back`, `machines_close_*`, `machine_icons`, `derrick`, `drill_parts`, `derrick_close`, `derrick_screen`, `accumulators`, `accumulator_screen`, `conduits`, `conduits_close`, `conduits_idle`, `depot_tanks`, `depot_tank_close`, `depot_water`, `depot_pipes`, `depot_power`, `depot_data`, `depot_creative`, `purge_screen`, `overclock_none`, `overclock_x`, `mars_sabatier`, `mars_sabatier_screen`, `fusion_power`, `tracking_station`, `tracking_screen*`, `observatory`, `observatory_eagle`, `catalogue_mars`, `catalogue_saturn`, `catalogue_orion`, and test-map shots `tm_machines`, `tm_pipes*`, `tm_accumulator*`, `tm_pump`. The test map section is `TestMap.machines` in `core/world/TestMap.java`.

## 7. Gotchas

- Any change to a conduit network's shape must call `ConduitNetwork.invalidate(level)` and `level.invalidateCapabilities(pos)`. Glow and content updates use `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE` on purpose so they do not invalidate anything.
- Re-entry guards matter: `CableEnergyHandler` and `PipeFluidHandler` use a `DISTRIBUTING` thread-local, the accumulator a `pushing` flag. Without them a block would push straight back into its own network.
- `ContainerData` slots are 16 bits. Energy is split in halves; generator burn time is capped at `Short.MAX_VALUE`; fluid amounts above 32,767 mB would not sync through a menu.
- In `AccumulatorMenu`, data slot 4 is the tier, not the working flag, so `MachineMenu.isWorking()` means nothing there.
- Stale comments: the `AccumulatorBlockEntity` class comment and the comment in `ModBlockEntities.registerCapabilities` still say the accumulator receives on five faces and gives through one; the code and the `accumulator` test use the all-faces charge/discharge setting.
- `PadFeed`'s comment says helium-3 travels in gas pipes, but `ConduitBlock.accepts` only treats hydrogen and oxygen as gases, so helium-3 and methane go through liquid pipes. `contentOf` shows them with the water colour.
- `MachineRecipeSync` only sends alloying, rolling, electrolysis, liquefaction and refining. Sabatier, helium-3 extraction and Casimir recipes are not sent, so the client-side filters fall back to "accept and let the server decide", and going by the class comment JEI cannot show them.
- `MachineBlockEntity.preRemoveSideEffects` is empty on purpose: contents leave on the item. Dropping them as well would duplicate them.
- A two-output machine stalls when either output is full; that is why purge exists.
- The water pump takes power only from its back and gives water only from its front (capability side check in `ModBlockEntities`).
- Derrick drops are computed with a plain netherite pickaxe (no fortune, no silk touch). Chunk mode needs `maxSide > 16`, so at least 4 mast levels.
- Satellite time uses overworld game time (`SatelliteManager.now`), which never goes back; observation windows use the overworld clock time, which `/time` can change.
- `ServerConfig.SATELLITE_LIFETIME` turns lifetimes on or off; with it off, satellites never expire.

## 8. Open work and known limits

- `CelestialBody` says the Moon, Mars, Titan and Europa are destinations and the other bodies will become ones later; bodies whose `Travel.reach` is null are not reachable yet.
- `ConduitNetwork.MAX_SIZE` is 1,024 conduits; machines beyond that are not served.
- Prospecting and derrick scans only read chunks already in memory (`getChunkNow`); unloaded terrain is skipped.
- A modular tank is at most 3x3x12, and fluid that no longer fits after a block is removed is lost.
