# Spaceport and rockets

## 1. What this part does

This part covers everything between "I have parts" and "the burn is over": designing a rocket, building a launch pad block by block from a ghost plan, building the rocket on that pad, fuelling it, running the launch sequence step by step, and flying (or piloting) the ascent. One block entity, `LaunchTableBlockEntity`, owns the pad state, the countdown, the flight and its outcome. Flight numbers come from a real step-by-step simulation that is time-warped to fit 20 to 50 seconds of game time. Crewed flights hand over to `CapsuleEntity` (phase2/flight) when the burn ends; see docs/flight-and-return.md.

## 2. Where the code lives

`src/main/java/com/orbitalis/phase1/launch/` holds only a `package-info.java`. Its Javadoc mentions countdown, weather and reliability, but all of that lives in `spaceport/`.

Rocket design, in `src/main/java/com/orbitalis/phase1/rocket/`:
- `RocketDesign.java`: layout of a rocket (up to 3 stages, payload, nose, one booster pair) and the 11-slot layout shared by rocket items and blueprints.
- `RocketParts.java`, `Propellant.java`: part data (mass, engine, tank, required research) and propellant pairs (density, solid, low thrust).
- `RocketStats.java`: Tsiolkovsky delta-v per stage, booster phase, liftoff mass and thrust, `Reach` ladder, design `Issue`s.
- `RocketFuel.java`: liquid propellant to load, in mB (`RocketFuel.required(stats)`).
- `RocketCatalog.java`, `RocketDraft.java`: proven launcher templates, and the editable draft with its own `isValid()` and codec.
- `DesignComputerBlock.java`, `DesignComputerBlockEntity.java`: the design workstation; `print()` turns a draft into a blueprint, the block entity keeps the shared draft.
- `RocketBlueprintItem.java`, `RocketItem.java`: printed plan and assembled rocket; both store the 11 slots in `DataComponents.CONTAINER`.
- `RocketPlan.java`: blocks to place above a table for a design (`Piece`: offset, block, source item, count), including the 3-wide crown of heavy launchers.
- `RocketScan.java`: reads a freely stacked column above the table and derives a design.
- `RocketPartBlock.java`, `RocketPartItem.java`: buildable rocket blocks; the item snaps onto ghost pieces through `LaunchTableBlockEntity.plannedPieceAt`.
- `EngineerWorkbenchBlock.java`: opens engineering studies (`core/research/EngineeringStudies`), required before printing or free building.
- `DraftingTableBlock.java`, `DraftingTableBlockEntity.java`: a board that displays one blueprint.

Pad structure, in `src/main/java/com/orbitalis/phase1/spaceport/`:
- `PadPlan.java`: pad blueprint (radius, stair or elevator tower, facing, gate and arm levels, compact test pad, legacy raised deck).
- `LaunchComplex.java`: world scan against the plan (`scan`, `missingPieces`, `missingBlocks`) plus mass and height limits.
- `PadKitItem.java`: pad kit; places the table and the flame deflector. Client preview in `client/PadKitPlacement.java`.
- `LaunchTableBlock.java`: right-click entry point (commission, build a layer, drop a blueprint, payload or rocket, open info).
- Pad blocks: `LaunchPadBlock`, `PadPartBlock`, `ManagedStructureBlock`, `FloodlightBlock`, `TowerRailingBlock`, `TowerStepBlock`, `StructurePartBlock` (model carrier only), `BoardingGateBlock`, `ElevatorBlock` with `ElevatorCabinEntity`, `FuelPortBlock` with `UmbilicalFluidHandler`.
- Rocket on the pad: `RocketBlock` (visible column) and `RocketHullBlock` (invisible flanks of 3-wide rockets), both placed and removed by the table.
- Lights: `PadLightBlock`, `PadLights`, `LedDriver`.
- Control: `LaunchConsoleBlock`, `TestConsoleBlock`, `PadLinks` (cable or wireless links), `WirelessModuleItem`, `MissionDisplayBlock` and `MissionDisplayBlockEntity`, `RecoveryRemoteItem`, `Workstation` with `WorkstationPartBlock`.

Launch and flight, also in `spaceport/`:
- `LaunchTableBlockEntity.java` (about 5,000 lines): pad state, fuel, sequence, countdown, guidance, flight steps, results, save and sync.
- `LaunchStep.java`: every command (ground steps, flight steps, pad tests).
- `FlightSimulation.java`, `FlightProfile.java`: the physics run and its time warp.
- `RocketMotion.java`, `RocketAttitude.java`: position offset and 3-axis orientation in flight.
- `RocketShape.java`: rocket silhouette (segments, diameter, boosters) derived from a design.
- `LaunchEffects.java` (client particles and sounds), `LaunchHeat.java` (server burn damage), `RocketBreakup.java` (accidents).

Client side, in `src/main/java/com/orbitalis/client/`: `render/LaunchTableRenderer`, `render/CapsuleRenderer` (draws crewed rockets), `screen/DesignScreen`, `screen/ConstructionScreen`, `screen/PadKitScreen`, `screen/LaunchConsoleScreen`, `screen/SequencePanel`, `screen/SequenceScreen`, `CockpitHud`, `FlightCorridor`, `PilotControls`, `EngineSound`, `DelugeSound`, `BreakupFx`.

## 3. How it works

### Designing a rocket

`DesignScreen` edits a `RocketDraft`. Each change goes out as `DesignEditPayload`; the design computer stores it and rebroadcasts `DesignStatePayload` to everyone at the same computer. Printing sends `DesignPrintPayload` to `DesignComputerBlock.print`, which checks: a design computer within 8 blocks, `draft.isValid()`, `RocketStats.isFlightReady()`, `lockedResearch` (each part's research, plus `vehicle_assembly` for 3 stages), and `EngineeringStudies.firstUnstudied`. It then takes one paper and the payload item (creative skips costs) and gives a `RocketBlueprintItem` named by `planName`.

`RocketStats.of` works from the top stage down so each stage carries everything above it. Boosters split stage 1 into two phases with the same stage number (`withBoosters`), so booster separation needs no sequence step. `Reach` comes from total delta-v for orbital tiers, or from the vertical apogee (100 km or more gives `SUBORBITAL`). Low-thrust stages (ion, sail) only count if the chemical stages already reach low orbit.

### Forming and commissioning a pad

1. The kit screen picks size and tower; `PadKitPlacement` sketches the plan and `PadKitPayload` makes the server place the table and deflector with `PadPlan.forKit`. Offered sizes are radius 2, 4, 5 (`PadPlan.SIZES`); radius 1 is the compact test pad (no tower, solid uncrewed rockets only, see `testPadProblem`).
2. The client shows missing pieces as ghosts (`clientScan`, capped at `MAX_GHOSTS` = 8000).
3. Right-click on the table with an empty hand needs the `launch_pad` research (`LaunchTableBlock.RESEARCH_PAD`, skipped in creative), calls `commission(true)`, then `buildLayer` places the lowest missing layer from the player's inventory.
4. `refresh()` runs every 40 ticks and immediately when any pad block calls `notifyStructureChanged`. It scans with `LaunchComplex.scan`, sets the `FORMED` state, hides managed blocks (`updateManaged`, the renderer draws them), retunes fuel ports, lights, gangways, and tries free building and rocket forming.
5. `isOperational()` is commissioned, complete (all plan blocks, clear sky above the table, deflector, trench, masts, tower) and not a retired size. Limits: `LaunchComplex.maxRocketMass` (20 t to 10,000 t by radius) and `maxRocketHeight` (tower levels minus 2, or 8 on the test pad).
6. The table needs FE (`POWER_CAPACITY` 200,000) and draws 20 FE per deck side per tick while working. A blackout (`tickPower`) closes the valves and scrubs a countdown.

### Building the rocket

- From a blueprint: `applyBlueprint` checks the pad, then `rocketPieces()` (`RocketPlan.pieces(design, plan.facing())`) shows as ghosts. `requiredPorts()` adds one `FuelPortBlock` per propellant at fixed spots at the tower foot. Pieces go in by `RocketPartItem` on a ghost, by `buildLayer`, or by the `ConstructionScreen` buttons (`ConstructionActionPayload`, `LAYER` or `ALL`).
- Free build: `tryFreeBuild` reads the column with `RocketScan.read`; the payload is handed over with a right-click (`offerCargo`). When the column is a complete rocket the table makes and applies its own blueprint (`freePlan`). `contradictsPlan` drops it if the column changes.
- `tryFormRocket` replaces the finished blocks with the rocket (`setRocket`, then `placeRocketBlocks`). `unformRocket` reverses it; the broken block drops `refundOf(piece)`. A rocket item can also be placed directly on the table.
- `copyPlan` (from `BlueprintCopyPayload`) prints a copy of the standing rocket.

### Fuelling

Pipes into a `FuelPortBlock` reach `UmbilicalFluidHandler`, then `fillFromArm` (rate-limited so a full load takes at least `FILL_TICKS` = 16 s), then `fill`. Propellant only enters with valves open, arm not retracted, power on, phase `IDLE`. RP-1 must be full before any cryogenic propellant is accepted. Water goes to the deluge reserve. `boilOff` runs every 200 ticks unless the tanks are pressurized or `ServerConfig.BOIL_OFF` is off. Valves left open on full tanks while fuel keeps arriving build overpressure (`tickSequence`): alarm from 70 %, burst at 30 s (`padFailure`).

### Launch sequence

Screens (`SequencePanel` in `LaunchConsoleScreen` or `SequenceScreen`) send `LaunchCommandPayload` with `STEP + ordinal`. `LaunchConsoleBlock.handleCommand` checks the player is at a console or seated in that rocket's capsule, refuses `IGNITE` from a console closer than `SAFE_DISTANCE` (8), and calls `table.request(step, agency)`.

- `request()` paces ground work: each operation has a duration (`operationTicks`) and blocks others (`busyStep`). `POLL` asks 6 stations (`stationGo`), valid for 90 s. `IGNITE` is refused after a no-go poll or with warm engines; igniting without a poll is allowed with a warning.
- `command()` applies the step. `VALVES` toggles. `PRESSURIZE` and `CHILL` hold 120 s. `INTERNAL` toggles internal power. `RETRACT` moves the arm and gangway and closes the valves. `DELUGE` uses water and runs 180 s. `ASSIST` cycles the assist level, gated by `gyroscopes` and `flight_computers` research.
- Which steps apply depends on `techOf(rocket)`: `SOLID`, `PRESSURE_FED`, `TURBOPUMP` (adds `CHILL`), `ADVANCED` (adds `INTERNAL`).
- `IGNITE` checks `isReadyToIgnite()` and pressure for liquids, enters `COUNTDOWN` at `IGNITION_TICKS` (3 s) and shifts `phaseStart` so client effects read T-3.
- At full thrust the clamps hold `HOLD_TICKS` (12 s), then cut off and scrub. `RELEASE` calls `release()`: early release, an unretracted arm (`padFailure`), a missing deluge (`scorchDeck`) and a partial load (`flameoutAt`) are paid for here.
- `liftoff()` records witnesses within 64 blocks, sends terrain surveys, creates the capsule if there is a cabin, removes the rocket blocks and the blueprint, forces the table chunk (`holdChunk`) and switches to `FLIGHT`.
- `startCountdown()` runs an automatic 30 s sequence. Only game tests and `WorldPreview` call it.

### Flight simulation and time warp

`FlightSimulation.of(stats)` integrates in 0.25 s steps: thrust, gravity reduced by horizontal speed, drag with a 7 km scale height. Liquid engines throttle to stay under 4 g. Orbital rockets pitch over as they spend delta-v, aim for 200 km above 60 km and cut off at orbital speed; others coast to apogee. It records events (`SPACE`, `STAGING`, `BURNOUT`, `ORBIT`, `APOGEE`), and `orbit(progress)` gives the osculating orbit.

`FlightProfile.warp` maps game ticks to simulation progress. While the rocket is in sight, game height is `ASCENT_RATE * t²` blocks (0.9) at `BLOCKS_PER_KM` = 16, and the simulation is sampled at the moment it reaches that height. Past `ASCENT_LIMIT` (420 blocks) or 90 % of peak altitude, the rest is spread over `afterSightSeconds` (6 to 21 s, plus 2 s per extra stage) with a smooth speed-up. The total is clamped to 20 to 50 s. `simProgress`, `gameProgress` (bisection), `altitudeKm`, `speed`, `stage` and `orbitKm` read through it. `tickFlight` announces each event when its simulated time is crossed.

### Visible trajectory

- `pathOffset(tick)`: height is `ASCENT_RATE * t²`; downrange is `FlightProfile.downrangeAtHeight` along the trench. The rocket climbs straight until it clears its tower (`clearTicks`, at least 70 ticks).
- `downrangeAtHeight` samples the simulated ground track every 2 blocks up to 2,400 (`rawPath`), scaled by `GROUND_SCALE` (0.6). `smoothPath` smooths the slope, blends the pitch-over over 60 blocks, keeps the angle monotonic (at most 0.3 degrees per block, capped at 85), then integrates. Sounding rockets get a 4 degree tilt and a slight bend.
- `targetPitch(progress)` is the slope of `pathOffset` over plus or minus 2 ticks.
- Server: `tickGuidance` calls `motion.glide(step, course, nose)` each tick. The path step is rotated from the path tangent into the nose direction, so a mis-pointed rocket drifts off the path and keeps the drift. A cabin without a pilot climbs straight up.
- Client: an uncrewed rocket is not synced per tick. `clientTick` re-places `clientMotion` at `pathOffset(flown)` and `renderAttitude` uses `RocketAttitude.following`; `LaunchTableRenderer` draws it with `renderAscent` and `renderDrift`. A crewed rocket is drawn by its capsule, which follows `table.flightOffset()` on the server.

### Manual piloting and the corridor

- Assist levels: 0 manual, 1 assisted (computer does throttle and cutoff), 2 automatic (every flight step, and closes valves when full). See `assistedSteps()`.
- In `CapsuleEntity`, the step key commands whichever flight step is open, direction keys feed `qteInput`, and `FlightHudPayload` goes to the pilot every 2 ticks.
- QTEs: 2 or 3 per piloted flight (`scheduleQte`), kept away from step windows; hold or press a key within 90 ticks. A miss leans the rocket 36 degrees for a while.
- Manual mode: `SteerPayload` reaches the capsule, which calls `pilotManually(manual, push)`. Manual lapses after 40 ticks without a new payload. `RocketAttitude.steerToward` turns the nose in world space and QTEs stop. `FlightPathPayload` sends `idealPath()` (one point every `PATH_STRIDE` = 4 ticks) on the first tick and every 100 ticks; `client/FlightCorridor` draws it.
- Costs go into `steerLoss`: thrust off-axis beyond 7 degrees, throttle below plan, or straying more than `CORRIDOR` (10 blocks). `achievedReach()` drops tiers when total delta-v plus 400 m/s grace minus `steerLoss` is no longer enough.
- Stress (`aeroStress`, limit 100): over 30 degrees off in dense air (first 320 ticks), over 50 degrees higher up (tumble), 21 per tick of block collision (`collisions`).
- Throttle (liquids only): minimum 0.4. During Max-Q (ticks 100 to 260) it must drop to 0.7 or less, which also completes the `THROTTLE` step.

### Flight steps and staging

`flightNeeded()` asks for `THROTTLE` (liquid fuel), `STAGE` (if the simulation stages), `FAIRING` (uncrewed rockets reaching space) and `CUTOFF` (orbital). `stagingTicks()` maps `STAGING` events to game ticks, never before tick 320, at least 160 ticks apart, and the last one before the cutoff window; each window lasts 140 ticks. `beginStaging()` records the cut, the stage separates 14 ticks later (`stagesPassed++`), and the next stage lights after `coastTicks` (30 to 70 ticks by propellant). `enginesOut()` is true in between. `flightBits()` packs all of this for screens. A missed throttle or staging loses the rocket. A missed fairing loses the payload and a missed cutoff costs a reach tier; either way the mission fails at the end.

When `timer >= flightTicks()`, success awards research (`ResearchManager.awardFlight`), deploys satellites (`SatelliteManager.onFlight`), probes (`ProbeMissions.onFlight`) and station modules (`StationManager.onFlight`), and pays 2 points per manual step plus witness points.

### Failures and breakup

On the pad (`padFailure`): early release, torn arm, overpressure. In flight (`loseInFlight`): flameout, Max-Q, missed staging, stress, collision, tumble. A capsule aboard is pulled away with `capsule.abort()`. `RocketBreakup.onPad` and `RocketBreakup.inFlight` schedule a chain of bursts, a shockwave, pad and terrain damage and debris. They send `BreakupPayload`, which `BreakupFx` plays on each client. `blastRadius(mass, fuelFraction, solid)` is clamped to 2.5 to 10 blocks. Damage follows `ServerConfig.ACCIDENT_DAMAGE` (`FULL`, `PAD_ONLY`, `NONE`) unless `RocketBreakup.forced` is set. Accidents are never random; only the debris spread varies.

## 4. Data and sync

`LaunchTableBlockEntity.saveAdditional` keys:
- Pad: `commissioned`, `tower_authorized`, `power`, and `plan_*` (`radius`, `elevator`, `facing`, `gate`, `arm`, `compact`, `raised`).
- Last scan: `pad_*` (`missing`, `radius`, `sky`, `deflector`, `trench`, `masts`), `tower_height`, `tower_base`, `tower_arms`.
- Rocket and build: `rocket`, `rocket_plan`, `free_cargo`, `free_plan`.
- Fuel: `rp1`, `oxygen`, `hydrogen`, `methane`, `helium3`.
- Sequence: `seq_*` (`valves`, `pressure`, `chill`, `internal`, `retracted`, `deluge`, `water`, `auto`, `hold`, `flameout`) and `assist`.
- Flight: `flight_attitude_0..6`, `flight_motion_0..5`, `flight_chunk_held`, `flight_steer_loss`, `flight_throttle`, `flight_throttle_program`, `flight_stress`, `flight_manual`, `flight_done`, `flight_missed`, `flight_stages`, `flight_cuts`, `flight_penalty`, `flight_payload_lost`.
- Run: `phase`, `timer`, `phase_start`, `agency`, `witnesses`, `last_result`, `last_points`.

QTE state, the ideal path, the breakup in progress and the overpressure counter are not saved.

Elsewhere: `DesignComputerBlockEntity` saves `draft`, `preset`, `selected`. `MissionDisplayBlockEntity` saves its links, page and owner. `ElevatorCabinEntity` saves `home` and `facing`. `PadLinks` keeps wireless links in SavedData `orbitalis:wireless_links`.

Sync: `sync()` calls `sendBlockUpdated`, and `getUpdateTag` is `saveCustomOnly`, so clients receive the whole saved state. Fuel level and overpressure set `syncPending` and are sent at most once per second.

Payloads in `src/main/java/com/orbitalis/core/network/`:
- Server to client: `LaunchStatusPayload` (console screen), `LaunchPadInfoPayload` (pad info screen), `ConstructionPayload`, `DesignStatePayload`, `FlightHudPayload`, `FlightPathPayload`, `BreakupPayload`, `SurveyPayload`.
- Client to server: `LaunchCommandPayload`, `DesignEditPayload`, `DesignPrintPayload`, `ConstructionActionPayload`, `BlueprintCopyPayload`, `PadKitPayload`, `PilotInputPayload`, `SteerPayload`, `SurveyRequestPayload`.
- Both ways: `ElevatorPayload`.

The server decides everything: sequence, fuel, guidance, attitude, steps, stress, results, breakup damage, `LaunchHeat`, pad lights. The client runs `clientTick`: tower clearance animation, lamp glow, `LaunchEffects`, engine and deluge loops, stage and fairing sounds, the uncrewed trajectory replay and ghost scanning. Both sides compute `FlightProfile` from the same `RocketStats`.

## 5. Assets and generators

- `tools/generate_launch_pad.py`: pad textures, the pad part kit (table, deflector, trench, deluge, tower blocks, boarding gate, elevator, gangway, masts, arms), the deck images `textures/entity/launch_pad_{top,bottom,side,mouth}_1..5.png`, `led_glow`, `shockwave`, `exhaust_flame` and the pad kit icon.
- `tools/write_fuel_ports.py`: only the `models/block/machine/fuel_port_*.json` models (rp1, lox, lh2, ch4, he3, water, energy, data).
- `tools/generate_rocket_parts.py`: buildable rocket blocks (for example `models/block/machine/rocket_engine_*.json`).
- `tools/generate_rocket_models.py`: on-pad rocket segments in `models/block/rocket/`, in slim, medium and large, plus booster and capsule variants.
- `tools/generate_methalox.py`: rewrites only the methalox engine and methane port outputs of the generators above.
- `tools/generate_consoles.py` (design computer, launch console, test console), `tools/generate_engineer_workbench.py`, `tools/generate_capsule.py` (also the rocket's capsule segment), `tools/generate_particles.py`.
- `tools/generate_sounds.py`: converts files from `tools/sounds/orbitalis sound/` and synthesizes pad sounds that have no file. This part uses `PAD_VALVE`, `PAD_HYDRAULIC`, `PAD_PURGE`, `PAD_OVERPRESSURE`, `PAD_CREAK`, `PAD_DELUGE_LOOP`, `PAD_ENGINE`, `WARNING_OVERPRESSURE`, `STAGE_SEPARATION`, `FAIRING_JETTISON`, `PART_PLACED`, `EXPLOSION_NEAR/MID/FAR`, `DEBRIS_FALL`.
- Some generated files have been touched up by hand: compare file dates before rerunning a generator.

## 6. Tests and previews

Game tests (`src/main/java/com/orbitalis/gametest/OrbitalisGameTests.java`):
- Design: `rocket_stats`, `flight_physics`, `rocket_shapes`, `design_memory`.
- Pad: `launch_complex`, `structure_reacts_instantly`, `layer_build`, `heavy_launch_pad`, `test_pad`, `pad_kit_deflector`, `pad_data_link`, `pad_tests`, `tower_elevator`.
- Build and fuel: `rocket_build`, `fuelling`, `tank_feeds_rocket`.
- Launch and flight: `launch_steps`, `launch_sequence`, `crewed_flight`, `piloted_flight`, `manual_corridor`.
- Helpers: `buildLaunchPad`, `tickTable`, `flyAttentively`, `repairPad`.

`core/world/TestMap.java` builds a test pad (`PadPlan.test(Direction.NORTH)`) and a crewed pad (`PadPlan.forKit(4, true, Direction.EAST)`).

`WorldPreview` shots (`src/main/java/com/orbitalis/client/dev/WorldPreview.java`):
- Pad: `large_pad`, `pad_under`, `arm_*`, `stair_tower*`, `mast_*`, `tower_*`, `elevator_*`, `pad_plan*`, `kit_screen`, `pad_blocks*`, `pad_night*`, `pad_day`, `huge_*`, `small_pad`, `pad_broken`, `pad_restored`, `deluge_test`, `deluge_real`, `retract_half`, `retract_end`.
- Design and build: `rocket_parts*`, `design_*`, `rocket_plan`, `construction_screen`, `pad_screen`, `workbench*`, `bench_screen`.
- Launch: `countdown_arms`, `countdown_tilt`, `deluge`, `ignition`, `liftoff`, `ascent`, `ascent_far`, `aftermath`, `console_*`, `flight_*`, `sequence_screen`, `weather_hold*`, `walls_flight_*`, `iso_map_liftoff`, `iso_map_climb`.
- Failures: `breakup_a` to `breakup_e`, `boom_*`, `pressure_burst`, `pressure_saved*`.
- Crewed: `crewed_*`, `ascent_pad`, `ascent_board`, `ascent_manual`, `pilot_hud*`.
- Test map: `tm_crewed_pad`, `tm_fx_launch`, `tm_side_launch`, `tm_side_pad_*`, `tm_rockets*`, `tm_test_pad`, `tm_boosters*`, `tm_rocket_*`, `tm_engines_low`, `tm_test_console*`, `tm_test_kit`.

## 7. Gotchas

- The trench direction always comes from the pad plan (`trenchFacing()`, `plan.facing()`), on the server and the clients alike. It used to be a field filled only by `clientScan()` on the client, so the server flew every rocket east whatever the pad's facing. Keep any new use on `trenchFacing()`.
- The client re-runs the same flight math as the server for uncrewed rockets. `FlightSimulation`, `FlightProfile` and `pathOffset` must stay deterministic and free of server-only inputs.
- The `FlightProfile` cache is keyed by `RocketStats` content (record equality) and holds 16 entries. This is on purpose: in single player, server and client hold equal but separate stats objects. `rocketStats()` itself caches by `ItemStack` identity.
- Timing constants follow sound file lengths: `ALARM_REPEAT_TICKS` (44, 2.18 s file), `OVERPRESSURE_SOUND_TICKS` (87), `CLEARANCE_TICKS` (109, the hydraulic sound). Update them if those files change.
- Flight step windows are fixed game ticks (Max-Q 100 to 260, dense air until 320), not simulation times. Flights are clamped to 20 to 50 s, so changing the warp moves every window.
- `refresh()` has a re-entrancy guard (`refreshing`) because it places and removes blocks itself.
- Rocket blocks are only the visible part. The table holds the rocket item, and breaking the table drops it, or only the blueprint for a rocket built from a plan.
- Static test switches (`RocketMotion.testLimit`, `PadPlan.retiredSizesAllowed`, `RocketBreakup.forced`) are global; tests must reset them.
- `holdChunk(false)` only releases a chunk the table forced itself (`chunkHeld`).
- `RocketMotion.step()` has no callers even though the class Javadoc describes it; the server uses `glide()` and the client `place()`.
- `setReliable()` stores a field that nothing reads, and `failuresEnabled()` (config `failuresEnabled`) has no callers.
- In `loadAdditional`, the `clientMotionTicks` reset is overwritten on the next `clientTick`.

## 8. Open work and known limits

- `phase1/launch` is an empty package.
- `LaunchTableBlockEntity.placeNext()` (an assembly arm drawing from item handlers) has no in-game caller; only the `rocket_build` test uses it.
- `LaunchCommandPayload.START` exists but `handleCommand` ignores it; the automatic countdown is reachable only from tests and previews.
- Low-thrust stages (ion, sail) do nothing during launch; the simulation stops at the last chemical stage.
- Pads with a tower at 3x3, and 7x7 pads, are retired: they cannot be commissioned and must be replaced with the kit.
- The rocket never goes more than `RocketMotion.LIMIT` (4,000 blocks) from its pad.
- Stale comments: the `LaunchTableBlockEntity` class Javadoc still says the rocket "will fly physically in a later step", and `RocketParts` says its values "will serve for flight".
