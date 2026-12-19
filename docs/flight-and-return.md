# Crewed flight, space passage, docking and return

## 1. What this part does

The crewed capsule (`CapsuleEntity`) is the vehicle the player rides from the pad to orbit and back. It hides under the fairing on the pad, carries the crew up with the rocket, crosses from the Overworld sky into the orbit dimension without a loading screen, docks with the agency station (by the flight computer or by hand), and brings the crew home through reentry and parachutes. The same entity also flies the Moon, Mars, Titan and Europa landings and the interstellar shuttle. On the client side this part covers the cockpit: controls, camera, HUD, guidance ribbons, the sky that turns Earth into space, and the flight sounds.

## 2. Where the code lives

Server and shared:
- `src/main/java/com/orbitalis/phase2/flight/CapsuleEntity.java`: the phase machine, seats, docking, manoeuvre nodes, landings on other bodies, save data.
- `src/main/java/com/orbitalis/phase2/flight/CrewRules.java`: cancels dismounting and incoming damage while `locksCrew()` is true.
- `src/main/java/com/orbitalis/core/registry/ModEntities.java`: the `CAPSULE` type (1.75 x 2.0, tracking range 16, update interval 1, `noSummon`).
- Owned by other parts but called constantly: `phase1/spaceport/LaunchTableBlockEntity` (flight simulation, `flightOffset()`, `attitude()`, `idealPath()`, `pilotManually()`, far surveys), `phase1/spaceport/FlightProfile` (`BLOCKS_PER_KM`), `phase2/station/StationManager` (`nearest`, `capsulePositionAt`, `insideOf`), `phase2/survival/SpaceRules` (dimension keys, `PARKING_HEIGHT`).

Client, all in `src/main/java/com/orbitalis/client/`:
- Controls and camera: `PilotControls.java` (key mappings, input and steer packets, first-person view tilted with the cabin, detached camera distance, hides vanilla HUD layers), `FlightCamera.java` (third-person broadcast camera from liftoff to docking), `RocketShake.java` (camera shake).
- HUD and guidance: `CockpitHud.java` (cockpit HUD for every phase), `CockpitAlerts.java` (four alert sounds), `OrbitMap.java` (map view on M), `FlightCorridor.java` (ideal ascent path and its card), `GuideTrail.java` (shared ribbon, dash and target geometry), `DockingGuide.java` (dock axis, port target, docking card).
- Sky and seamless passage: `SpaceTransition.java` (Overworld sky turning into space), `OrbitArrival.java` (Overworld to orbit handover), `EarthReturn.java` (orbit to Overworld handover), `SkyBodies.java` (planet below the orbit, moons, scale constants), `SpaceSky.java` (custom skybox `orbitalis:deep_space`), `PlanetSurface.java` (client cache of the pad's far surveys), `WarpLoadingScreen.java` (transparent dimension-change screen).
- Sound: `EngineSound.java` (engine loop per launch table, plus `thrust()` and `rumble()`), `CapsuleSounds.java` (reentry, parachute and lander loops), `LoopSound.java` (keyed looping sound with fades).
- Rendering lives with the rendering part: `client/render/CapsuleRenderer.java` draws the cabin, the whole rocket during ascent, falling stages, plumes, plasma, parachutes and the cockpit screen.

## 3. How it works

### Phase machine

`CapsuleEntity.Phase` has PAD, ASCENT, COAST, REENTRY, CHUTE, LANDED, ABORT, ORBIT, LUNAR_DESCENT, LUNAR_ASCENT, MARS_ENTRY and POWERED_DESCENT. `setPhase()` resets `timer` and enables collisions only for CHUTE and LANDED. The server `tick()` switches on the phase:

- PAD: created by `LaunchTableBlockEntity.capsule(true)` and placed with `attachTo()`. Discarded if the table no longer holds a crewed rocket. `tickLaunchCommand()` sends the launch status every 10 ticks, and the LAUNCH key opens the launch sequencer.
- ASCENT: started by `launch(reach)` at liftoff (the table also calls `setRocket()` and `setManualChute(assist < 2 && !autoSequence)`). Follows the rocket, then `endOfBurn()` picks the next phase.
- COAST: suborbital flights, and orbital flights that do not go to the orbit dimension (no crew, or no orbit dimension). Two 200-tick orbits, or a 100-tick apogee, then REENTRY in place.
- ORBIT: `tickOrbit()` handles the deorbit descent, nodes, undocking, the station approach and the parked hints.
- REENTRY: `tickReentry()` falls at up to `REENTRY_SPEED` (4 blocks per tick) with a slow random drift. Below `CHUTE_WINDOW` (450 blocks above ground) the chutes are armed by the computer, or by the pilot's CHUTE key when `isManualChute()`. Armed chutes open at `CHUTE_HEIGHT` (140). Unarmed at 0.6 blocks means `crash()`.
- CHUTE: `tickChute()` eases the sink rate down to 0.42 while the canopy inflates over `CHUTE_INFLATE_TICKS` (25). `land()` on ground or water, then research rewards.
- LANDED: falls 0.3 per tick if the ground disappears. Sneak and right click an empty landed capsule to get it back as `asItem()`. On another world, `tickMoonDeparture()` waits for LAUNCH held 60 ticks.
- ABORT: `abort()` is called by the table when the launcher fails. The escape tower pulls along the nose for 40 ticks, then REENTRY from rest. Without the `launch_escape` research the crew takes 12 damage (creative players excepted).
- Other bodies: nodes call `translunar`, `transmars`, `transtitan` or `transeuropa`, which teleport to the target dimension above `originX/originZ` (300 for Moon and Europa, 420 for Mars and Titan). Moon and Europa use the automatic LUNAR_DESCENT. Mars goes MARS_ENTRY down to `HANDOVER_HEIGHT` (170), then POWERED_DESCENT, flown by hand in manual and assisted modes (STEP fires the engine, pitch, yaw and roll tilt the lander; contact limits `SAFE_SINK`, `SAFE_SLIDE`, `SAFE_TILT`). Titan uses REENTRY and parachutes. LUNAR_ASCENT climbs for 120 ticks, then `enterOrbit(..., true)`, or `returnToShip()` for the interstellar shuttle.
- `crash()` sends a `BreakupPayload`, ejects and kills the crew (creative players survive), and explodes with power 4.5. Terrain is only damaged off the Moon, Mars, Titan, Europa and the exoplanets. A creative pilot on another world keeps the vessel so they are not stranded.

First-time milestones pay research points: crewed suborbital 150, crewed orbital 300, Moon 500, Mars 900, Titan 1200, Europa 1500.

### Following the rocket during ascent

The server keeps `followingRocket` true while the table is in `Phase.FLIGHT` and the capsule is in ASCENT, and mirrors it to the synced `FLYING` flag. Each tick it sets the capsule position to the table centre plus `table.flightOffset()` (height `BASE_Y + max(0, offset.y)`), stores `burnVelocity`, and copies `FLIGHT_KM`, `ATTITUDE`, `STAGES` and `COASTING` from the table. The pilot's STEP key fires whichever of THROTTLE, STAGE, FAIRING or CUTOFF is open in `table.flightOpen()`. Direction keys go to `table.qteInput()` unless the pilot has taken manual control. A `FlightHudPayload` goes to the pilot every 2 ticks.

On the client the capsule draws the whole rocket itself from the synced `ROCKET` stack, so cabin and rocket can never drift apart. `clientFlight()` lays the smoke trail and plays stage separation sounds. The static `CLIENT_FLYING` map and `flyingFrom(table)` let `EngineSound` find the capsule. When following stops, the client keeps `separatedShape` so the last stage visibly falls away.

After burnout, `endOfBurn()` keeps a crewed orbital capsule climbing on `burnVelocity` (vertical speed grows up to 6 blocks per tick, horizontal speed decays by 0.97) until it is above `SPACE_HANDOFF_Y` (830) and has spent `SEPARATION_COAST` (60) more ticks. Then `enterOrbit()` resets the origin to the pad centre, looks up the agency station with `StationManager.nearest()` (skipped for Moon, Mars, Titan and Europa ships) and teleports into `SpaceRules.ORBIT`. With a station, the capsule arrives on the dock axis at `max(28, (viewDistance + 1) * 16 + 24)` blocks out; without one it parks at `PARKING_HEIGHT`, offset 48 blocks on x for a free orbit.

### Seamless passage from the Overworld sky

`SpaceTransition` only looks at camera height, `seenHeight()`, which is the larger of the camera Y and `seaLevel + flightKm * BLOCKS_PER_KM`. As it rises:
- the sky darkens between 220 and 800 blocks and the fog turns blue;
- game clouds fade out between 200 and 330;
- the Earth seen from above (`SkyBodies.earthFromAbove`) appears beyond the terrain from 150 to 270, with fog distance stretched up to 30 times;
- the game sun, moon and stars swap for `SpaceSky` ones at the same place;
- between 560 and 770 the terrain is covered by the Earth drawn 220 blocks from the camera, first blended (`COVER_BLEND`), then opaque with depth (`COVER_DEPTH`).

Every frame `onAfterSky` calls `OrbitArrival.note()` with altitude, ground offset, sun, moon and survey site. When the client changes from the Overworld to the orbit dimension while `OrbitArrival.expecting()` is true (an ascending capsule noted at 700 blocks or more in the last 40 ticks), the arrival becomes active: Earth altitude eases to `SkyBodies.ALTITUDE` over 160 ticks, ground scrolling ramps up over 200 ticks, sun and moon move to their orbit places over 600 ticks, the player's yaw and pitch are restored for 6 ticks and the avatar is hidden until it remounts. `hidingLoad()` keeps `WarpLoadingScreen` transparent. Both directions log "Arrivée en orbite" or "Retour sur Terre" with "sans coupure" or "ordinaire".

`SkyBodies.planetBelow()` draws a spherical cap with a pixel ground texture, the real surveys from `PlanetSurface` on top (country 128, orbit view 32 and region 6 blocks per cell, 256 by 256 cells), clouds, haze and the atmosphere limb. The surveys come from `LaunchTableBlockEntity.tickFarSurvey()` through `SurveyPayload`. A finished survey goes to players within 320 blocks of the pad, players within 64 blocks get all of them again at liftoff via `sendSurveys()`, and `PlanetSurface` keeps the 8 most recent sites and uses the nearest within 20,000 blocks.

With an Iris shader pack active (`SpaceSky.shadersActive()`, by reflection), `SpaceSky` draws nothing and `SpaceTransition` only tints the game sky.

### Coming back

The deorbit is either a DEORBIT node or the end of an undock. `deorbit()` in the orbit dimension with a crew sets `descent = 1` and `FLIGHT_KM` to `ORBIT_KM` (382). `tickDescent()` lowers the altitude over `DESCENT_TICKS` (140) along `t*t`, down to `(REENTRY_HEIGHT - seaLevel) / BLOCKS_PER_KM`, about 52 km. On the client, `SkyBodies.render()` sees `EarthReturn.descending()`, grows the Earth from `flightKm`, glides the ground to the arrival point with `EarthReturn.glide()`, fades the surveys and calls `EarthReturn.note()`. `isAtmosphericEntry()` is already true below 110 km, so shake and the reentry loop start before the dimension change. Then `reenter()` teleports to the Overworld at `(originX, 900, originZ)` in REENTRY at full speed.

`EarthReturn` mirrors `OrbitArrival`: it expects the switch when a descending capsule was noted below 90 km in the last 40 ticks, eases sun and moon over 160 ticks, fades surveys in over 60 ticks, and covers the remount gap with an orange plasma glare that fades 12 ticks after the player is back aboard.

### Manual piloting on the ascent

G (`PilotControls.MANUAL`) toggles `manual` while the capsule follows its rocket or approaches a station. Pitch keys push the nose toward the top or bottom of the screen and yaw keys toward its sides; `steer()` turns that into a world vector from the camera axes and sends a `SteerPayload` on change and at least every 5 ticks. On the server, `setSteer()` resets `steerAge`, and manual control only holds while `++steerAge < 40`. `table.pilotManually()` takes over from the flight computer and drops pending QTEs. The capsule sends a `FlightPathPayload` with `table.idealPath()` (one point every `PATH_STRIDE` = 4 ticks, relative to the pad centre and `BASE_Y`) on the first manual tick and every 100 ticks.

`FlightCorridor` draws 60 points (12 seconds) of that path ahead of the nearest point, smoothed by `GuideTrail.smooth()`. It is green up to 6 blocks off, orange up to `LaunchTableBlockEntity.CORRIDOR` (10), red beyond, with dashes to the point 10 steps ahead once more than 5 blocks off. Leaving the corridor costs speed on the server side. `FlightCorridor.lookAhead()` also feeds the chase camera and the preview test pilot.

### Docking by hand

Without manual control, `tickApproach()` first recentres on the dock axis (lateral error over 0.15), then advances at `clamp(total * 0.035, 0.012, min(2.5, 0.45 + max(0, total - 40) * 0.03))` and docks below 0.02 blocks. With G on, `PilotControls.steer()` maps pitch keys to forward and back along the view, yaw keys to sideways, and the roll keys (Z and C) to down and up. `tickManualApproach()` adds `RCS_ACCEL` (0.006) per tick in that direction, caps speed at `RCS_MAX` (1.2) and never damps it. Within `CAPTURE_DISTANCE` (0.45) the capsule docks if its speed is at most `CONTACT_SPEED` (0.12), otherwise it bounces back at 40 percent with a warning.

`DockingGuide` draws a 60-block ribbon along +z from the port, coloured by lateral offset (green up to 0.35, orange up to 1.5), dashes when off axis, and a port target that turns red when faster than `CONTACT_SPEED` within 12 blocks. Its top card shows distance, speed, offset and a small sight.

Once docked, `locksCrew()` is false and dismounting puts the player at `StationManager.insideOf(station)`. Holding RETURN for 40 ticks calls `undock()`; `tickDeparture()` waits 20 ticks, backs out along +z for 80 ticks while accelerating, then calls `deorbit()`.

### Manoeuvre nodes

In orbit, MOON (sprint by default) plans the transfer the ship can make and RETURN plans the deorbit (`planNode()`). After `NODE_LEAD` (100 ticks for deorbit, 400 for transfers) the pilot has `NODE_WINDOW` (120 ticks) to start the burn by holding the node key. Delta-v builds by `target / NODE_BURN` per tick, and the pilot must release between `NODE_MIN` (95 percent) and `NODE_MAX` (110 percent), where the computer cuts off. A missed window restarts the countdown, a burn left too short is cancelled, and the other key cancels before ignition. Targets are 120, 3150, 3600, 7600 and 6300 m/s for deorbit, Moon, Mars, Titan and Europa. `OrbitMap` previews the resulting orbit with the vis-viva equation.

### HUD

`CockpitHud.onGui()` picks one screen: `OrbitMap` if open; `drawFlight()` while a `FlightHudPayload` is less than 20 ticks old (timeline, decision card, QTE, corridor card, telemetry, T+ clock); `drawDescent()` in POWERED_DESCENT (navball, height, sink, drift, tilt, fuel and advice); `drawReturn()` for the other post-separation phases (phase name, height or orbit values, chute state and prompt, `drawNode()`, action key); `drawGround()` from `LaunchStatusPayload` on the pad. Drawing sets alert bits, and `CockpitAlerts.tick()` repeats MANEUVER every 50 ticks and keeps CRASH, STALL and DEPLOY as loops held 4 ticks after the last request. Short status lines come from the server's `tell()` as action bar messages. `PilotControls.onLayer()` hides the hotbar, health, food, crosshair and similar layers in a cabin.

### Camera

`FlightCamera` switches first person to `THIRD_PERSON_BACK` while the capsule follows its rocket, is in ASCENT, or is undocked in orbit after a seamless arrival, and restores the previous view after 10 ticks without those conditions (so a dimension change does not reset it). After 40 idle ticks it circles at 0.18 degrees per tick toward an 8 degree pitch. When the pilot flies by hand, it instead chases after 10 idle ticks, looking at the corridor 2 seconds ahead with pitch clamped to -18 to 20. Any mouse movement gives control back. `PilotControls.onCameraDistance()` backs off to `clamp(height * 1.5 + 8, 14, 72)` for a rocket on the pad, in flight or just separated (160 ticks), and eases exponentially. In first person, `PilotControls.onCamera()` composes the cabin attitude with the player's look, and `onPlayer()` hides seated players once the cabin tilts (`|w| < 0.985`). `RocketShake` runs after it at low priority and scales by the screen effect option.

## 4. Data and sync

Synced entity data: `PHASE`, `TABLE`, `BASE_Y`, `ATTITUDE`, `ROCKET` (item stack), `FLYING`, `STAGES`, `COASTING`, `FLIGHT_KM`, `CHUTE_ARMED`, `MANUAL_CHUTE`, `LUNAR`, `MARTIAN`, `TITANIAN`, `EUROPAN`, `VARIANT`, `BURNING`, `FUEL`, `NODE`, `NODE_TIMER`, `NODE_DONE`, `DOCKED`, `APPROACHING`.

Saved (`addAdditionalSaveData`): phase, timer, reach, lunar, variant, node state, martian, titanian, europan, shuttle, descent fuel and velocity, drift, origin, station, docked, chute_armed, fall and sink speed, manual_chute, base_y, attitude, table. Not saved: `descent`, `departing`, `dockVelocity`, `burnVelocity`, `coastTicks`, held-key counters, steering state, `FLIGHT_KM` and the rocket stack.

Network payloads (`src/main/java/com/orbitalis/core/network`, registered in `ModNetwork`, client handlers in `OrbitalisClient`):
- `PilotInputPayload` (client to server): held command bits (pitch, yaw, roll, STEP, LAUNCH, RETURN, MOON, CHUTE). Sent on change and every 5 ticks; the server clears them after 20 ticks of silence. Only the first passenger (`isPilot`) is accepted.
- `SteerPayload` (client to server): manual flag and push vector for ascent and docking, same pilot check.
- `FlightHudPayload` (server to pilot, every 2 ticks during ascent): altitude, speed, stress, flight bits, window, assist, ticks, QTE.
- `FlightPathPayload` (server to pilot): the ideal path for the corridor; the decoder caps it at 30,000 floats.
- `LaunchStatusPayload` (server to pilot on the pad, every 10 ticks), `SurveyPayload` (far surveys), `BreakupPayload` (crash, to clients within 256 blocks).

The server owns phases, positions, attitude, docking, nodes, chutes and crashes. Clients interpolate movement (`InterpolationHandler`, 2 steps), slerp the attitude, draw the rocket and particles, and own sky, HUD, camera and sounds.

## 5. Assets and generators

- Capsule models: `assets/orbitalis/models/block/machine/capsule*.json` (whole, shell and cabin for Mk1, Mk2 and Mk3, plus `capsule_stick`), `machine/parachute.json`, `machine/lander.json`, and the rocket sections `models/block/rocket/capsule_*.json`. Textures: `textures/block/capsule_*.png` (screen and side are animated); entity textures `exhaust_flame.png`, `exhaust_puff.png`, `engine_glow.png`.
- Generators in `tools/`: `generate_capsule.py` (Mk1 model, textures and stick, uses `model_kit.check_overlaps`), `generate_capsule_variants.py` (Mk2 Horizon, Mk3 Odyssey), `generate_machine_models.py` (parachute canopy and lines, lander gear), `generate_rocket_parts.py` (rocket capsule sections), `generate_titan.py` (Titan ship), `generate_launch_pad.py` (plume and puff textures), `generate_particles.py` (engine glow, exhaust particles).
- Sounds: `tools/generate_sounds.py` converts the source files in `tools/sounds/orbitalis sound/capsule/` (alerts, landing, lander engine, parachute deploy and loop, reentry loop, stage separation) and `station/` (docking, undocking), and builds the `pad_engine` loop.
- The space sky, planet textures, clouds and survey images are painted at runtime in `SpaceSky`, `SkyBodies` and `PlanetSurface`; there are no files for them.

## 6. Tests and previews

Game tests in `src/main/java/com/orbitalis/gametest/OrbitalisGameTests.java`: `capsule_seats`, `orbit_elements`, `manoeuvre_nodes`, `crewed_flight`, `flight_physics`, `piloted_flight` (orbital flight and return, spin breakup with abort and chutes, the same crashing without chutes), `manual_corridor`, `docking` (approach, soft contact, undock), `moon`, `mars_landing`, `titan_landing`, `europa`, `shuttle_stows`. The test server only has the Overworld (see the comment in `spaceRules`), so the passage to the orbit dimension and the descent back are checked with previews.

Preview shots in `src/main/java/com/orbitalis/client/dev/WorldPreview.java` (filter with `-Porbitalis.previewOnly=name,prefix_*`):
- Ascent: `ascent_pad`, `ascent_board`, `ascent_manual` (test pilot), `ascent_00` to `ascent_51` every 34 ticks and `ascentfine_00` to `ascentfine_39` every 6 ticks around the passage; also `sky_low`, `sky_high`, `sky_edge`, `sky_space`, `crewed_flight_*`, `pilot_hud*`.
- Orbit and docking: `orbit_approach`, `orbit_docked`, `orbit_dock_board`, `orbit_dock_manual`, `orbit_dockf_00` to `orbit_dockf_39`, `orbit_undocking`, `orbit_node*`, `orbit_map*`, cockpit views `orbit_cockpit_*`, `orbit_mk2_*`, `orbit_mk3_*`.
- Return: `orbit_return_board`, `orbit_return_go`, `orbit_returnf_00` to `orbit_returnf_43`, `capsule_chute`, `capsule_landed`.
- Other worlds: `moon_arrival`, `moon_landed`, `mars_arrival`, `mars_landed`, `titan_chutes`, `titan_landed`, `tm_proxima_shuttle_chutes`.

Test helpers on the entity: `parkInOrbit()`, `parkForTest()`, `deorbitForTest()`, `deorbitNow()`, `startApproach()`, `previewNode()`, `startLunarDescent()`, `startMarsDescent()`, `startTitanEntry()`, `startEuropaDescent()`, `liftoffNow()`, `setDrift()`. `PilotControls.testPilot(true)` flies the corridor or docks automatically for captures.

## 7. Gotchas

- Scales must agree: `FlightProfile.BLOCKS_PER_KM` is 16, `SkyBodies.BLOCKS_PER_UNIT` is `16 * 6371 / 150` (about 680 blocks per sky unit), and `SkyBodies.ALTITUDE` (9 units) equals `CapsuleEntity.ORBIT_KM` (382 km). Change one, check the others.
- `EarthReturn.progress()` hard-codes the arrival altitude as 52 km, while `tickDescent()` computes it from `REENTRY_HEIGHT` (900) and the real sea level.
- Two orbit altitudes coexist: the sky and descent use 382 km, but `drawReturn()` shows `FlightProfile.ORBIT_ALTITUDE_KM` (200 km) and `OrbitMap` uses it as the parking orbit.
- The seamless handovers rely on a chain of heights: sky fully black at 800, terrain covered at 770, arrival expected from 700, handoff at 830, reentry spawn at 900, return expected below 90 km. Moving one breaks the hidden seam.
- `coastTicks++` sits behind `getY() < SPACE_HANDOFF_Y ||`, so the 60-tick separation coast only starts counting once the capsule is above 830, not at burnout.
- Only the launch table force-loads a chunk (its own) during flight. The capsule relies on its riders for loading; the `docking` test force-loads chunks because the capsule "can freeze" otherwise. After a seamless arrival the station starts beyond view distance.
- `setPhase()` leaves `noPhysics` true in ORBIT, yet `tickManualApproach()` uses `move(MoverType.SELF)` and zeroes velocity on blocked axes. Verify that the hull really stops the capsule before relying on it.
- `PilotControls.manual` is one static flag for both ascent and docking and is never reset, so a pilot who arrives with G still on starts the approach by hand.
- Timeouts: pilot keys are dropped after 20 ticks without a packet, steering after 40; the client resends every 5 ticks.
- Every new world with an atmosphere must add its entry phase to `isAtmosphericEntry()` (shake and reentry sound depend on it).
- Sound lengths are hard-coded: `CapsuleSounds.DEPLOY_TICKS` (32, for a 1.64 s file) and `CockpitAlerts.MANEUVER_REPEAT` (50, for a 2.18 s file).
- `EngineSound` keeps a reference to its world because the game stops ticking the sound on a dimension change without stopping it; without that, the cabin would keep shaking forever.
- The Javadoc of `drawDescent()` still says the pilot lies on his back; crews are seated upright everywhere else.

## 8. Open work and known limits

No TODO or FIXME notes in this part. Limits stated or visible in the code:
- With a shader pack, the custom space sky is not drawn and only the game sky colours change.
- Players are not rendered while the cabin is tilted, because the game can only seat a character upright.
- Uncrewed orbital capsules never enter the orbit dimension; they coast in place and come down.
- A save during the deorbit descent or an undock does not resume it (`descent`, `departing` and `FLIGHT_KM` are not saved).
- The orbit dimension cannot be covered by game tests.
