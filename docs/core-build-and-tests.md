# Core, build, tests and tooling

## 1. What this part does

This part is the skeleton of the mod: the two entry points, every registry, network and config registration, the creative tab and its test content, and the space facility structures. It also covers everything around the code: the Gradle build and its custom tasks, data generation and translations, the in-game test suite, the test map, the dev-only screenshot tools, and the optional JEI integration.

## 2. Where the code lives

Java paths are relative to `src/main/java/com/orbitalis/`.

Entry points and switches
- `Orbitalis.java`: common entry. Registers the startup config first, then every `DeferredRegister`, the game tests, the server and client configs, rover attributes, and two global tick listeners (`ConduitNetwork::onLevelTick`, `ShipJump::onServerTick`). `Orbitalis.id(path)` builds `orbitalis:` ids.
- `OrbitalisClient.java`: client entry (`dist = Dist.CLIENT`). Config screen, menu screens, pipe tints, space skybox, block entity and entity renderers, picture-in-picture renderers, particle providers, fluid models, Titan methane fog, and every client-bound payload handler. It also fills the static relays that let common code open client screens or play sounds (`GuideBookItem.screenOpener`, `ShipyardConsoleBlock.screenOpener`, `EngineerWorkbenchBlock.screenOpener`, `LaunchTableBlockEntity.engineSound` and `delugeSound`, `LifeSupportBlock.hum`, `PadKitItem.airClick` and `blockClick`, `ResearchManager.clientView`).
- `core/Features.java`: content kept "in reserve". `interstellar()` reads `StartupConfig.HIDE_INTERSTELLAR`; `hidden()` and `hiddenItems()` check a fixed `INTERSTELLAR_ITEMS` list; `InterstellarCondition` gates recipes.

Registries (`core/registry`)
- `ModBlocks` (every block plus its item, sectioned by phase; test blocks `CREATIVE_ENERGY_SOURCE`, `CREATIVE_FLUID_SOURCE` and `CREATIVE_TANKS`, one per fluid), `ModItems`, `ModBlockEntities` (also registers capabilities in `registerCapabilities`), `ModEntities` (capsule, elevator cabin, rover, rotor drone), `ModFluids`, `ModMenus`, `ModRecipes` (machine recipe types and serializers, the keep-energy recipe, the `interstellar` condition).
- `ModDataComponents` (suit modules, archive plan, fluid content, stored energy, machine fluids, overclock), `ModParticles`, `ModSounds` (sources in `tools/sounds/orbitalis sound/`, converted by `tools/generate_sounds.py`), `ModFeatures` (crater, Europa terrain), `ModBiomeSources` (Proxima), `ModStructures` (`space_facility`, its two piece types, the `archive_blueprint` loot function), `ModTags` (common `c:` tags), `ModCreativeTabs`.

Network (`core/network/ModNetwork.java`): registers all 42 payloads under protocol `VERSION = "1"`. Server-bound handlers live here, client-bound handlers in `OrbitalisClient`. Payload groups:
- Research: `ResearchSyncPayload`, `UnlockResearchPayload`.
- Launch control: `LaunchStatusPayload`, `LaunchPadInfoPayload`, `LaunchCommandPayload`, `BreakupPayload`, `ElevatorPayload` (both ways).
- Flight: `FlightHudPayload`, `FlightPathPayload`, `PilotInputPayload`, `SteerPayload`.
- Design and construction: `DesignStatePayload`, `DesignEditPayload`, `DesignPrintPayload`, `ConstructionPayload`, `ConstructionActionPayload`, `BlueprintCopyPayload`, `PadKitPayload`, `StudyPayload`.
- Satellites and surveys: `SatelliteStatusPayload`, `SatelliteCommandPayload`, `ObservatoryPayload`, `ProspectPayload`, `SurveyPayload`, `SurveyRequestPayload`.
- Atlas: `AtlasTilePayload`, `AtlasSitesPayload`, `AtlasOpenPayload`, `AtlasRequestPayload`, `AtlasSitesRequestPayload`, `AtlasMarkerPayload`, `UplinkOpenPayload`.
- Station and suit: `StationStatusPayload`, `StationRequestPayload`, `SuitStatusPayload`.
- Drill derrick: `DerrickStatusPayload`, `DerrickCommandPayload`.
- Interstellar: `ShipHelmPayload`, `WarpPayload`, `ShipJumpPayload`, `ShipShuttlePayload`, `ShipyardActionPayload`.

Config (`core/config`)
- `StartupConfig`: `config/orbitalis-startup.toml`, `hide_interstellar` (default false). Read at launch only.
- `ServerConfig`: `saves/<world>/serverconfig/orbitalis-server.toml`, synced to clients: `realism`, `failuresEnabled`, `fuelConsumptionMultiplier`, `costMultiplier`, `kesslerSyndrome`, `satelliteLifetime`, `boilOff`, `accidentDamage` (FULL, PAD_ONLY, NONE), `giveGuideBook`.
- `ClientConfig`: `config/orbitalis-client.toml`, `particleDensity`, `metricUnits`.

Creative and test content (`core/creative`)
- `CreativeRockets`: twelve ready-made rockets, in order: sounding, liquid test, orbital, satellite launcher, crewed suborbital, crewed orbital, station launcher, lunar, Mars, Titan, Europa, fusion. Used by the test map, the game tests and the captures, not by the creative tab.
- `CreativeSourceBlock` and `CreativeSourceBlockEntity`: endless energy or fluid source. The fluid source cycles fluids on right click; each creative tank gives one fixed fluid.
- `CreativeResearchItem`: research dossier, unlocks every node and adds 10,000 points.
- `ModCreativeTabs`: one tab, every item in registration order except `ModItems.ROCKET`, `CREATIVE_FLUID_SOURCE` and hidden items.

World (`core/world`)
- `SpaceFacilityStructure`: a space facility, normal or abandoned (about one in three), small or large. `FacilityKind` lists `WEATHER_STATION`, `RESEARCH_CENTER`, `OBSERVATION_CENTER`, `CONTROL_CENTER` and their chest loot tables.
- `FacilityLayout` (site plan, random quarter turn and mirror), `FacilityPiece` (one building in its own frame, worn when abandoned), `FacilityGroundPiece` (plaza, paths, fence, in world coordinates), `FacilityBuilders` (building plans), `FacilityBuilding` (footprints), `FacilityStyle` (material palettes), `FacilityFurnitureBlock` (server rack), `FacilitySalvage` (original equipment breaks into scrap, player-placed blocks stay whole), `ArchiveBlueprintFunction` (loot function that writes an archive rocket plan).
- `TestMap`: builds the test map (section 4).

Other
- `core/item/ComponentItem`: crafting component with a generic tooltip plus `<id>.desc`.
- `core/agency`, `core/util`, `core/multiblock`, `compat/create`: `package-info.java` only.
- `datagen/`: `OrbitalisDataGenerators` and its providers (section 7).
- `gametest/OrbitalisGameTests.java`: all game tests (section 5).
- `client/dev/`: `WorldPreview`, `GuidePreview`, `ItemSheetScreen`, `TooltipSheetScreen` (section 6).
- `compat/jei/`: `OrbitalisJeiPlugin` with `MachineRecipeCategory` (arc foundry, rolling mill, Casimir chamber) and `FluidRecipeCategory` (electrolyzer, liquefier, refinery, Sabatier reactor, helium-3 extractor). It also registers the induction and melting furnaces as smelting stations, and removes hidden items at runtime.

## 3. Build and run

You need JDK 25; the foojay resolver in `settings.gradle` downloads it if missing. The build uses ModDevGradle 2.0.148. `gradle.properties` pins `minecraft_version=26.2`, `neo_version=26.2.0.88`, `jei_version=30.39.0.232` and `mod_version=0.11.1`, and turns on the configuration cache, build cache and parallel builds. `generateModMetadata` fills `src/main/templates/META-INF/neoforge.mods.toml` from those values (JEI is an optional, client-side dependency).

Always add `-Porbitalis.altBuild=true`. With it, `build.gradle` moves the build directory to `build-alt/`. A client started with `gradlew runClient` reads its classes from `build/` while it runs; replacing them under it crashes it with `NoClassDefFoundError`. With the property, a compile, test or deploy never touches `build/`.

```
./gradlew compileJava -Porbitalis.altBuild=true          # compile
./gradlew jar -Porbitalis.altBuild=true                  # jar in build-alt/libs/orbitalis-<version>.jar
./gradlew runClient -Porbitalis.altBuild=true            # dev client, game dir run/
./gradlew runServer -Porbitalis.altBuild=true            # dedicated server, --nogui, run/
./gradlew runGameTestServer -Porbitalis.altBuild=true    # every game test, then exit
./gradlew runData -Porbitalis.altBuild=true              # datagen into src/generated/resources
./gradlew runClient -Porbitalis.altBuild=true -Porbitalis.worldPreview=true -Porbitalis.previewWorld=<copy> "-Porbitalis.previewOnly=name,prefix_*"
./gradlew runClient -Porbitalis.altBuild=true -Porbitalis.guidePreview=true
./gradlew deployTestMapLocal -Porbitalis.altBuild=true   # rebuild the test map into run/saves only
./gradlew deployCurseForge -Porbitalis.altBuild=true     # jar + JEI + test map into the CurseForge instance
```

Runs declared in `neoForge.runs`:
- `client`: sets `neoforge.enabledGameTestNamespaces=orbitalis`. If `run/mods` holds a jar whose name starts with `iris`, it also sets `neoforge.disableGlValidation=true`, because dev GL validation crashes under Iris shaders.
- `server`: `--nogui`, game tests enabled.
- `testMap` (task `runTestMap`): a windowless server in `run/testmap` with `orbitalis.testMap=true`.
- `gameTestServer`: game tests for the `orbitalis` namespace. Its throwaway world lands in `run/gametestserver/`.
- `data`: `clientData()` with `--all --output src/generated/resources --existing src/main/resources`.
- Every run logs at DEBUG with `forge.logging.markers=REGISTRIES`.

Properties (pass with `-P`):
- `orbitalis.altBuild`: build into `build-alt/`.
- `orbitalis.worldPreview`: start `WorldPreview` and quick-play into `orbitalis_render` by default.
- `orbitalis.previewOnly=a,b,c*`: keep only these shots; a trailing `*` matches a name prefix.
- `orbitalis.previewWorld=<folder>`: quick-play another world from `run/saves`, for either preview tool.
- `orbitalis.guidePreview`: start `GuidePreview` and quick-play into `orbitalis_preview` by default.
- `orbitalis.guideResearchOnly`: with `guidePreview`, skip the manual chapters.
- `curseforge_instance_dir`: CurseForge instance, default `<user.home>/curseforge/minecraft/Instances/Orbitalis` (commented example in `gradle.properties`).

Custom tasks (group `orbitalis`):
- `deployCurseForge` (Copy): copies the jar and the `curseforgeMods` configuration (JEI) into `<instance>/mods`. It first deletes any other `orbitalis-*.jar` there, since two jars of the mod stop the game from starting. It is finalized by `deployTestMap` and `deployTestMapLocal`.
- `prepareTestMap`: deletes the old world in `run/testmap`, writes `eula.txt` and a `server.properties` for a flat, structure-free, creative, peaceful, offline world named `Orbitalis - Carte de test`, with no spawn protection. `runTestMap` depends on it.
- `deployTestMap` and `deployTestMapLocal` (Sync, both depend on `runTestMap`): copy the built world to `<instance>/saves/Orbitalis - Carte de test` and to `run/saves/Orbitalis - Carte de test`, skipping `session.lock`. If the target's lock is held (the map is open in a game), the task skips with a message.

## 4. Test map

`TestMap` listens for `ServerStartedEvent` and does nothing unless the system property `orbitalis.testMap` is true, which only the `testMap` run sets. It enables commands, confirms the experimental-world warning, freezes time at 6000 with clear weather, disables mob spawning, sets the spawn to `0 -60 0`, builds every zone, saves, then halts the server. Ground level is `Y = -60`.

Zones (overworld unless noted):
- Welcome plaza at spawn: a sign with the mod version and the build date, then one clickable sign per destination (seven per row), each running a `tp` command.
- Block gallery from `x = 24, z = -40`: every block in `ModBlocks.BLOCKS` on a concrete pedestal with its name, twelve per row. It skips the `TECHNICAL` set (`workstation_part`, `structure_part`, `airlock_leaf`, `glass_door_leaf`, `rover_model`, `rotor_drone_model`, `rocket`, `tower_elevator`), liquid blocks and hidden content.
- Storage at `-6, -14`: every item in `ModItems.ITEMS`, 27 per chest.
- Suits at `-14, -4`: three armor stands (orange suit, white suit, white suit with every module).
- Running machines around `-24, 10`: fusion reactor fed by creative tanks, Sabatier reactor, Casimir chamber, helium-3 extractor, both electric furnaces (the induction furnace overclocked, x8 module set to x4), the water pump over a 4x2 pool, a square of four solar panels, the four panel tiers, the four accumulator tiers, and the drill derrick at full height.
- Rockets from `0, 40`: each `RocketCatalog` template twice, 12 blocks apart. The first row shows the loose construction blocks, the row 16 blocks behind shows the assembled rocket. Two extra assembled launchers with solid boosters (`orbital`, `heavy`) close the second row.
- Test pad: launch table at `-20 -60 40`, commissioned, with a solid sounding rocket, creative power, the test console ten blocks south linked by data cable, and two colored RP-1 and LOX lines.
- Crewed pad: launch table at `-62 -60 40`, 9x9 kit with elevator tower, `CreativeRockets.crewedOrbital()`, creative power and four fuel lines (RP-1, LOX, LH2, CH4).
- Space facilities from `x = 160, z = 160`: each `FacilityKind` twice (normal and large, then abandoned and small), forced through `SpaceFacilityStructure.forcedLarge` and `forcedAbandoned`.
- Station in `orbitalis:orbit` at `0 100 0`: core, nodes and one module of each kind (`StationShowcase`). When interstellar is shown, the shipyard and a finished ship with a fully charged warp core are added.

Teleport destinations: blocks, machines, rockets, test pad, crewed pad, one per facility, station, Moon `0 140 0`, Mars `0 160 0`, Titan `0 150 0`, Europa `0 80 0`. When interstellar is shown, it adds Proxima b, TRAPPIST-1e, Kepler-452b and Tarantula b, each with its orbit dimension. Sign labels use the `testmap.orbitalis.*` lang keys.

The rule: the map is rebuilt on every deploy and must show everything the mod adds, in the same place each time. The gallery and storage pick up new blocks and items on their own. Anything that needs to be running, assembled or wired (a new machine, pad, structure, dimension) needs its own spot in `TestMap.java`, a teleport sign if it is a new zone, and lang keys for its label.

## 5. Game tests

All tests live in `OrbitalisGameTests`. Each one is a `Consumer<GameTestHelper>` registered in `Registries.TEST_FUNCTION` through the `FUNCTIONS` deferred register, then declared in `registerTests` (`RegisterGameTestsEvent`) as a `FunctionGameTestInstance`. They all use the environment `orbitalis:default` and the structure `minecraft:empty`. `spaced(environment, structure, maxTicks)` sets the time limit (20 to 1600 ticks) and a 15-block padding, because a launch pad tower overflows the empty structure.

To add a test: add a `DeferredHolder` to `FUNCTIONS`, add an `event.registerTest(Orbitalis.id("name"), new FunctionGameTestInstance(HOLDER.getKey(), spaced(...)))` line, then write the method. Run them all with `runGameTestServer`, or in a dev client with the `/test` command (ids are `orbitalis:<name>`).

The 71 tests, by topic:
- Machines and power: `machines_process_items`, `machine_slot_rules`, `machines_keep_energy`, `machines_keep_contents`, `electric_furnaces`, `overclock`, `fusion_power`, `accumulator`, `solar_groups`, `solar_array`, `water_pump`, `drill_derrick`, `creative_sources`, `workstation_wings`.
- Fuels, tanks, pipes and cables: `fuel_production_chain`, `refinery_makes_rp1`, `helium3_and_methane`, `cryogenic_storage`, `tanks_keep_contents`, `modular_tank`, `fluid_purge`, `pipe_extraction`, `pipe_kinds`, `pipe_colors`, `pipes_carry_fluids`, `cables_carry_energy`, `conduits_glow`.
- Launch pads, construction and displays: `launch_complex`, `structure_reacts_instantly`, `rocket_shapes`, `heavy_launch_pad`, `rocket_build`, `layer_build`, `tower_elevator`, `test_pad`, `pad_tests`, `pad_kit_deflector`, `pad_data_link`, `display_sources`, `display_pages`, `design_memory`.
- Launch, fuelling and flight: `launch_sequence`, `launch_steps`, `tank_feeds_rocket`, `fuelling`, `rocket_stats`, `flight_physics`, `orbit_elements`, `manoeuvre_nodes`, `piloted_flight`, `manual_corridor`, `crewed_flight`, `capsule_seats`, `docking`.
- Satellites and research: `satellites`, `research_rules`.
- Survival and stations: `space_rules`, `station_air`, `station_modules`, `station_roles`.
- Destinations: `moon`, `mars_landing`, `titan_landing`, `europa`, `drone_sortie`.
- Interstellar: `proxima_world`, `trappist_world`, `kepler_world`, `tarantula_world`, `orbital_shipyard`, `shuttle_stows`.

## 6. Preview captures

`WorldPreview` runs on client ticks when `orbitalis.worldPreview` is set. It turns off pause-on-focus-loss, frees the mouse, waits 60 ticks after the world loads, builds the shot list in `buildShots()`, then plays the shots one by one and stops the game. Each `Shot` record holds a name, a server-side `setup`, a camera position (`x, y, z, yaw, pitch`) and `settle`, the ticks to wait before the capture. The image is grabbed at tick `settle` and the next shot starts three ticks later. Files go to `run/world_preview/screenshots/NN_name.png`, where `NN` is the index in the (filtered) list.

How the camera is placed depends on the shot name:
- Default: relative to the scene origin `4000, 200, 4000` in the overworld (a platform high up, so the world below stays intact).
- `orbit_`, `moon_`, `mars_`, `titan_`, `europa_`: that dimension; on the Moon, Mars, Titan and Europa, heights count from the ground at the origin. `titan_lake` uses a methane lake found by `findTitanLake`.
- `site_`: relative to the facility found by the last `findSite` (works like `locate`). `inside_`: inside a building chosen by `lookInside`, with the shot's yaw added.
- `tm_`: absolute coordinates on the test map, nothing built. The sub-prefix picks the dimension (`tm_proxima`, `tm_proxima_orbit`, `tm_trappist`, `tm_kepler`, `tm_tarantula` and their `_orbit` forms; `tm_station` and `tm_orbit` go to the orbit; the rest stay in the overworld).
- An `x` of `NaN` means the setup places the camera itself.

To add a scene: add `SHOTS.add(new Shot(...))` in `buildShots()`, or use `look(name, setup, x, y, z, tx, ty, tz, settle)`, which aims the eyes at a target point. In the setup, use `set` and `fill` (relative to the origin), `at`, `run(level, command)` and helpers such as `hover`, `camera` and `closeScreen`. Shots usually start with `gamemode spectator @a`, a fixed time and clear weather. A `null` setup keeps the scene left by the shots before it. Then run with `-Porbitalis.previewOnly=yourshot`. Diagnostic log lines start with `APERCU`.

`ItemSheetScreen` (items at 4x scale on inventory cells, to judge hotbar thumbnails) and `TooltipSheetScreen` (every tooltip as the game builds it, in columns) are opened by some `WorldPreview` setups.

`GuidePreview` runs when `orbitalis.guidePreview` is set. It waits 40 ticks in the world, then captures the manual's contents page, two pages of every chapter in `GuideChapters.ALL` (demonstrations shown at their last step), three research tree views with a fake research state, and nine control screens with fake payloads (tracking station, sequencer, launch console, prospecting, engineer workbench, design computer, pad kit, elevator panel, launch pad). Each screen settles 15 ticks. Files: `run/guide_preview/screenshots/guide_NN_<chapter>_pageN.png`, `research_N_N.png`, `screen_N_N.png`.

## 7. Translations and datagen

`gradlew runData` runs `OrbitalisDataGenerators`, which registers every provider on `GatherDataEvent.Client`. Output goes to `src/generated/resources`, which `build.gradle` adds as a resource folder:
- `EnUsLanguageProvider`, `FrFrLanguageProvider` (`datagen/lang`): `assets/orbitalis/lang/en_us.json` and `fr_fr.json`.
- `OrbitalisModelProvider`: blockstates, block models and item models under `assets/orbitalis/`. Many of them point at 3D models written by the Python scripts in `tools/` into `src/main/resources`.
- `OrbitalisRecipeProvider` (via its `Runner`): `data/orbitalis/recipe` and recipe advancements. Interstellar recipes are saved with `InterstellarCondition`.
- `OrbitalisBlockLoot` through a `LootTableProvider`: `data/orbitalis/loot_table/blocks`.
- `OrbitalisBlockTagsProvider` and `OrbitalisItemTagsProvider` (block tags copied to items): tags under `data/orbitalis`, `data/c` and `data/minecraft`.
- `OrbitalisWorldGen.BUILDER`: configured and placed features plus the `add_ores` biome modifier for bauxite, lithium and titanium.

Data kept by hand in `src/main/resources/data/orbitalis/`: dimensions, dimension types, damage types, world clocks, the rest of the worldgen (biomes, noise settings, density functions, structures, structure sets), the five facility chest loot tables in `loot_table/chests/`, and tags. `.bbmodel`, `.gitkeep` and datagen `.cache` files are excluded from the jar.

Translations: English and French come from the two providers. The 20 other files are kept by hand in `src/main/resources/assets/orbitalis/lang/`: `de_at`, `de_ch`, `de_de`, `es_ar`, `es_cl`, `es_ec`, `es_es`, `es_mx`, `es_uy`, `es_ve`, `fr_ca`, `it_it`, `ja_jp`, `ko_kr`, `pl_pl`, `pt_br`, `pt_pt`, `ru_ru`, `uk_ua`, `zh_cn`. Today each holds exactly the same 2,526 keys as the generated `en_us.json`. Nothing generates or checks them, so a key added to the providers has to be added to all 20 by hand.

## 8. Gotchas

- `build.gradle` only checks that a property is present: `-Porbitalis.altBuild=false` still builds into `build-alt/`, and the same goes for `worldPreview`, `guidePreview` and `guideResearchOnly`.
- `generateModMetadata` writes to the fixed path `build/generated/sources/modMetadata`, even with `altBuild`.
- The startup config is registered before the registries on purpose: `Features` is read while content registers. A change applies only on the next launch, and a server and its clients must share `hide_interstellar`. A new interstellar item has to be added to `Features.INTERSTELLAR_ITEMS` to be hidden.
- Client-only classes stay out of common code. Common code calls the client through the static relays that `OrbitalisClient` fills. A client-bound payload is registered in `ModNetwork` with `playToClient` (no handler) and handled in `OrbitalisClient.registerPayloadHandlers`. Bump `ModNetwork.VERSION` when a payload's content changes.
- Send through `ModNetwork.send` or `sendNear`: they skip players without the channel, such as mock players in tests.
- The creative tab lists every registered item automatically. `ModItems.ROCKET` and `CREATIVE_FLUID_SOURCE` are left out on purpose.
- An invisible or multi-part block must join `TestMap.TECHNICAL`, or the gallery will try to place it alone.
- `CONTROL_CENTER` is always large, so the "abandoned and small" control center on the test map is large too.
- The `tm_` shots hard-code test map coordinates (test console `-20 -60 50`, crewed pad `-62 -60 40`, station at `0 100 0`, ship helm around `59 99 0`). Moving things in `TestMap` breaks them.
- Captures change the world they open (spectator mode, built scenes, launches, a station core at `0 100 60` in orbit). Run them on a disposable copy of the test map in `run/saves` (a simple folder name is easiest to pass), never on the one `deployTestMapLocal` maintains.
- `previewOnly` also drops the setups of the shots it filters out. A shot with a `null` setup depends on an earlier shot, so include that one too, for example with a `prefix*` pattern.
- `WorldPreview` gives up after 900 ticks if the world never opens and logs which screen blocked it. `GuidePreview` has no such guard and keeps waiting.
- The game test server only has the overworld. Tests must handle `getLevel(SpaceRules.ORBIT)` and similar lookups returning `null`; the orbit dimension itself is checked in game.
- Tests use global static hooks: `PadPlan.retiredSizesAllowed` (allows the small 3x3 pads they build) and `RocketBreakup.forced` (overrides accident damage, set back to `null` afterwards). `CreativeRockets.all()` is often read by index, so keep its order.
- `deployTestMap` and `deployTestMapLocal` replace the whole save folder when they run, so anything changed in that save is lost.

## 9. Open work and known limits

- Create integration is only a placeholder: `compat/create/package-info.java` says it waits for a Create release for Minecraft 26.2.
- `core/agency` (agencies, budgets, contracts, missions), `core/util` and `core/multiblock` (multiblock engine) contain only their `package-info.java`.
- `ServerConfig.REALISM` and `ServerConfig.KESSLER_SYNDROME` are defined and translated but not read anywhere else in the code.
- Game tests cannot load the mod's dimensions, so the planet tests check terrain distribution and plant rules rather than the worlds themselves.
- `Features` still describes interstellar travel as content "in reserve for a next version", though it is now shown by default.
- The default `GuidePreview` world `orbitalis_preview` is not in `run/saves` right now (only `orbitalis_render` and the test map are), so pass `-Porbitalis.previewWorld`.
