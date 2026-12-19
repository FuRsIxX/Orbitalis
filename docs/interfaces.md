# Interfaces, manual, research and atlas

## 1. What this part does

This part draws every Orbitalis screen that is not a plain machine inventory: the launch console, the rocket design computer, the pad kit, construction sites, the station dashboard, the shipyard, the skill tree, the in-game manual and the world atlas. All of them share one small drawing kit (`Ui`) that gives the mod its dark "control room" look. It also owns the research system (agencies, points, technologies) that gates most content, and the atlas backend that records the world surface and serves it as map tiles.

## 2. Where the code lives

Paths are relative to `src/main/java/com/orbitalis/`.

Shared kit and plumbing

- `client/screen/Ui.java`: colours, panels, cards, buttons, pills, bars, text fitting and the tween animator.
- `client/screen/UiMotion.java`: open animation for mod screens and GUI-scale fitting for `Ui.Sized` screens.
- `client/screen/BlockScreen.java`: marker interface for screens opened from a block.
- `client/ScreenGuard.java`: closes a `BlockScreen` when its block disappears; makes the inventory key close mod screens.
- `client/screen/SequencePanel.java`: the launch checklist, drawn inside both the console and the sequencer.
- `OrbitalisClient.java`: registers menu screens, payload handlers that open screens, and the static screen-opener hooks.

Launch and rockets

- `client/screen/LaunchConsoleScreen.java`: mission control, opened by right-clicking a launch console (`LaunchConsoleBlock`).
- `client/screen/SequenceScreen.java`: the launch sequencer alone, from a test console (`TestConsoleBlock`) or from inside a capsule.
- `client/screen/LaunchPadScreen.java`: pad info, right-click on a formed pad (table, slab or rocket); has a copy-plan button.
- `client/screen/PadKitScreen.java`: choose pad size and tower, opened by using the pad kit (`PadKitPlacement.use` / `useOn`).
- `client/screen/DesignScreen.java`: the design computer, opened when the server sends `DesignStatePayload` with `open`.
- `client/screen/ConstructionScreen.java`: rocket construction site, right-click on the table of a pad where a rocket waits to be built.
- `client/screen/ElevatorScreen.java`: elevator stop panel, right-click the cabin floor while standing inside (`ElevatorCabinEntity.interact`).
- `client/screen/EngineerScreen.java`: engineer workbench studies (`EngineerWorkbenchBlock.screenOpener`).

Orbit, station and interstellar

- `client/screen/TrackingStationScreen.java`: satellite radar and the "Prospecting" tab, right-click on a tracking station.
- `client/screen/ObservatoryScreen.java`: observations and catalogue, opened from a button in the tracking station screen.
- `client/screen/StationScreen.java`: station dashboard on a station terminal (`StationScreen.accept`).
- `client/screen/ShipyardScreen.java`: orbital shipyard console (`ShipyardConsoleBlock.screenOpener`).
- `client/screen/ShipHelmScreen.java`: interstellar ship helm, opened by `ShipHelmPayload`.
- `client/screen/SuitWorkbenchScreen.java`: suit workbench (menu `ModMenus.SUIT_WORKBENCH`).

Research

- `client/screen/SkillTreeScreen.java`: the agency skill tree and "Goals" tab, opened with K (`client/SkillTreeKey.java`).
- `client/research/ClientResearch.java`: client copy of the agency research, display only.
- `core/research/`: `ResearchTree` (9 domains), `ResearchNode`, `ResearchNodes` (all technologies), `AgencyResearch` (state and rules), `ResearchSavedData`, `ResearchManager` (server side, sync, gating), `ResearchMilestones`, `ResearchGoals`, `EngineeringStudies`, `ResearchCommand` (`/orbitalis research`).

Manual

- `client/screen/GuideScreen.java`: the manual reader (index and scene player).
- `client/guide/GuideScene.java`, `GuideScenes.java`: animated 3D demos and their registry.
- `client/guide/GuideSceneRenderState.java`, `GuideSceneRenderer.java`: picture-in-picture block renderer.
- `core/guide/GuideChapter.java`, `GuideChapters.java`: chapter list; `GuideBookItem.java`: the book; `GuideBookGift.java`: gives it on first login.

Atlas

- `client/screen/AtlasScreen.java`: full-screen world map.
- `client/render/AtlasMap.java`: client tile cache; `AtlasPainter.java`: shaded cube painter; `IsoMap.java`: the launch console navigation map, built on the same tiles.
- `core/atlas/`: `AtlasAccess` (who may open it), `AtlasTiles` (tile server), `AtlasStore` (recorded surface), `AtlasSites` (installations), `AtlasMarkers` (agency pins), `StationSurvey` (whole-planet survey for the tracking station globe).
- `client/UplinkKey.java`: N key for the suit helmet uplink; `phase1/satellite/MissionTabletItem.java`: the tablet.

Tooltips

- `client/RocketPartTooltips.java`: rocket, part, tablet and recovery remote tooltips.
- `client/StoredContentTooltip.java`: fluids and energy carried by a broken tank or machine.

Machine screens (covered in `docs/industry-and-resources.md`): `MachineScreen`, `ProcessingMachineScreen`, `CombustionGeneratorScreen`, `FluidMachineScreen`, `CryogenicTankScreen`, `AccumulatorScreen`, `DerrickScreen`, `FluidGauge`.

## 3. How it works

### The Ui kit

`Ui` is a static toolkit, not a widget system. Each screen draws itself with it.

- Colours: `BG` (panel background), `SURFACE` / `SURFACE_HI` (cards), `LINE` / `LINE_HI` (rules and outlines), `TEXT` / `MUTED` / `DIM` (text levels), `ACCENT` (blue), and the three states `OK` green, `WARN` amber, `BAD` red. Colour is reserved for meaning.
- `panel`: shadow, rounded fill, faint top sheen, outline and a short accent stripe on the top edge.
- `card(raised)`: lighter surface laid on a panel. `glass(accent, presence)`: translucent in-flight card with a coloured left edge, fading with `presence`.
- `button(label, hovered, enabled, primary, color)`: filled when primary, outlined otherwise, dimmed when disabled; label is upper-cased and fitted.
- `pill` / `pillRight` / `pillWidth`: status tag (dot plus word); amber and red pills pulse.
- `bar`: thin gauge that slides to its value and fills on open. Also `heading` (small grey capitals), `big` (enlarged value), `row` (name ... value), `right`, `dot`, `hline`, `shadow`, `click` (UI sound).
- Animation: `tween(key, target, from, rate)` keeps a value per key and eases it toward the target. `key(kind, x, y, w, h)` builds the key from the element's kind and rectangle, so screens store nothing. A tween unseen for 400 ms restarts from `from`; stale ones are purged. Inside `Ui`, kind 1 is button hover and kind 2 is bars; screens use other kind numbers (3, 40 to 42) for their own tweens. Helpers: `easeOut`, `mix`, `alpha`, `pulse`, `time`.

`Ui.Sized` is for fixed-size screens: `designWidth()` and `designHeight()`. On `ScreenEvent.Init.Post`, `UiMotion` lowers the GUI scale one step at a time until the screen plus a 4 px margin fits the window, then restores it with `resizeGui()` on close (a client tick check is the safety net). Sized screens: Construction 420x236, Derrick 400x194, Design 420x248, LaunchPad 360x236, PadKit 392x240, Sequence 330 wide, ShipHelm 250x222, Shipyard 420x250, SuitWorkbench 420x248. Other screens size their panel from the window (`LaunchConsoleScreen` and `StationScreen` take the window minus 16 px up to a maximum, `EngineerScreen` clamps to 380..430 by 220..256) or are full screen (Guide, SkillTree, Atlas).

`UiMotion` also animates opening: over 0.2 s the screen rises 6 px, grows from 96.5 % and comes out of a dark veil. It applies to classes under `com.orbitalis.client.` (not `client.dev`, not `LevelLoadingScreen`), and only when opened from the game, not from another mod screen.

### Layout conventions

- Any text that may overflow goes through `Ui.fit` (cut with an ellipsis) or `Ui.lines` (wrap to a max line count). `Ui.row` cuts the name, never the value. `LaunchConsoleScreen.fitted` shows the full text on hover when it had to cut.
- Information reads in three levels: a status pill (colour plus a word), one plain sentence, then the detail on hover or with Shift. See `AccumulatorScreen`, `LaunchConsoleScreen.extractSummary`, `ObservatoryScreen`, `ShipyardScreen` section hover, `SuitWorkbenchScreen` and the part tooltips. `DesignScreen` also blinks the faulty spot in red and lists each problem with its fix in the bottom strip.
- All mod screens return `isPauseScreen() == false`.

### How a screen gets its data

Common code cannot reference client classes, so blocks either send a payload or call a static hook set in the `OrbitalisClient` constructor (`GuideBookItem.screenOpener`, `EngineerWorkbenchBlock.screenOpener`, `ShipyardConsoleBlock.screenOpener`, `PadKitItem.airClick` / `blockClick`).

The usual payload pattern: the server sends a status payload with `open = true` and the handler in `OrbitalisClient.registerPayloadHandlers` calls `setScreen`. Later payloads with `open = false` go to the open screen (`update`, `receive` or `accept`). Open screens poll: console and sequencer every 4 ticks (`LaunchCommandPayload.REFRESH`), station and observatory every 20 ticks, tracking station every 40, atlas sites every 40 (`SITES_EVERY`). `DesignScreen.tick` sends a `DesignEditPayload` whenever the draft changes, so other players on the same computer see it. `ShipyardScreen` reads the world directly and asks nothing.

### The manual

`GuideChapters.ALL` is the ordered table of contents. Each `GuideChapter(id, section, icon)` maps to `guide.orbitalis.<id>.title`, `guide.orbitalis.<id>.text` and `guide.orbitalis.section.<section>`. Sections: basics, machines, fuels, progress, rockets, spaceport, orbit, crew, exploration. Interstellar chapters are filtered out when `Features.interstellar()` is false.

`GuideScreen.layout` formats chapter text without changing it: paragraphs split on `\n\n`, a single-line first paragraph becomes the highlighted "in short" lead, lines starting with `- ` get a bullet, `1.` numbers are drawn in the accent colour.

Scenes are built in `GuideScenes` with `GuideScene.builder(chapterId)`: `step()` opens a step, then `block`, `lit`, `remove`, `marker`, `flow`, `stopFlows`. Captions are `guide.orbitalis.<id>.scene.<n>`, numbered from 1. Current scenes: energy, arc_foundry, rolling_mill, conduits, fuels, cryogenics, storage, quarry, test_pad, launch_complex, pad_9x9, pad_11x11. A step lasts 100 ticks. Blocks render through `GuideSceneRenderer`, registered in `registerPictureInPictureRenderers`; its `project` / `unproject` let the screen pick the block under the mouse. `ConstructionScreen` and `ShipyardScreen` reuse the same render state for their rotating 3D views.

### Research and gating

An agency is a vanilla team (`team:<name>`) or a lone player (`player:<uuid>`), see `ResearchManager.agencyKey`. `AgencyResearch` holds points, unlocked nodes, milestones, flights and a `revision` counter; `ResearchSavedData` stores all agencies in the overworld data. Nodes are declared in `ResearchNodes` with tree, icon, base cost, column, row and prerequisites (which may cross trees). Cost is scaled by `ServerConfig.COST_MULTIPLIER`; cost 0 means starting knowledge.

Points come from `ResearchMilestones` (first time an item is in a member's inventory, checked every 40 ticks), `ResearchManager.awardFlight` (first-reach bonus, flight data, science payload, telemetry), the crewed and landing bonuses listed in `ResearchGoals`, and engineering studies. `ResearchGoals` only classifies goals by tier (INDUSTRY to MARS) for the Goals tab; rewards are paid where the event happens.

`SkillTreeScreen` sends `UnlockResearchPayload`; `ModNetwork.onUnlockResearch` calls `ResearchManager.unlock` and always re-syncs, so a refused click corrects the client. Gating uses `ResearchManager.isUnlocked(player, nodeId)` (save on the server, `ClientResearch` copy on the client) and `mayPlace(context, nodeId)` for blocks. Creative mode always passes. `EngineeringStudies` turns a technology into usable hardware: `EngineerScreen` sends `StudyPayload`, `check` returns a `Problem`, and `DesignScreen` shows unstudied parts greyed with a padlock.

### The atlas

`AtlasAccess.allowed` accepts three sources: a launch console within 32 blocks, a mission tablet in hand, or a helmet with `SuitModule.UPLINK` (N key). Tablet and uplink need the `mission_tablet` technology, the overworld and a telecom relay satellite, and stop working 256 blocks from where they were opened.

Server side, `AtlasTiles` cuts the world into 32-cell tiles (plus a 2-cell margin) at 9 scales, 1 to 256 blocks per cell. Visited places come from `AtlasStore` (surface height and colour recorded on chunk load and unload, region files under `data/orbitalis_atlas`); unvisited places are predicted from the generator off-thread. The known radius is 1536 blocks plus 1280 per observation satellite, up to 4096. `AtlasSites` tracks pads, consoles and tracking stations, loaded or not; `AtlasMarkers` keeps agency pins.

Client side, `AtlasScreen` calls `AtlasMap.want` for the visible tiles (8 requests per tick at most), and `AtlasMap` sends `AtlasRequestPayload` for the missing ones. `AtlasMap` paints them off-thread with `AtlasPainter`, installs 6 per frame, keeps 180 images and refreshes a shown tile every 600 ticks. While a tile is missing, the coarser or finer tiles already held stay on screen. The view has four orientations (nw, ne, se, sw); layers cover installations, flights, danger zones, weather and satellites; right-click places a pin.

### Tooltips

`RocketPartTooltips` shows a rocket's reach, mass, delta-v and payload orbit. Parts follow the three levels: the required technology (green when unlocked), one summary line, and full specs while holding Shift. `StoredContentTooltip` reads the `FLUID_CONTENT`, `MACHINE_FLUIDS` and `STORED_ENERGY` data components.

## 4. Data and sync

Payloads live in `core/network` and are registered in `ModNetwork.register` (protocol `VERSION = "1"`, bump it when a payload's content changes). Client handlers are in `OrbitalisClient`, never loaded on a dedicated server. `ModNetwork.send` skips players without the channel.

- Server to client: `ResearchSyncPayload`, `LaunchStatusPayload`, `LaunchPadInfoPayload`, `DesignStatePayload`, `ConstructionPayload`, `SatelliteStatusPayload`, `ProspectPayload`, `ObservatoryPayload`, `StationStatusPayload`, `ShipHelmPayload`, `SurveyPayload`, `AtlasTilePayload`, `AtlasSitesPayload`, `AtlasOpenPayload`, `DerrickStatusPayload`.
- Client to server: `LaunchCommandPayload`, `DesignEditPayload`, `DesignPrintPayload`, `PadKitPayload`, `ConstructionActionPayload`, `BlueprintCopyPayload`, `StudyPayload`, `UnlockResearchPayload`, `SatelliteCommandPayload`, `SurveyRequestPayload`, `StationRequestPayload`, `ShipyardActionPayload`, `ShipJumpPayload`, `ShipShuttlePayload`, `AtlasRequestPayload`, `AtlasSitesRequestPayload`, `AtlasMarkerPayload`, `UplinkOpenPayload`, `DerrickCommandPayload`.
- Both ways: `ElevatorPayload` (the server opens the panel, the client sends back the chosen stop).

Research sync sends one list of strings: node ids, plus milestones prefixed `study/` (engineering studies) or `goal/` (reached goals). `ResearchManager` sends it on login, after each change, and on any server tick where the agency's `revision` moved. The server is the authority everywhere: `mayPlace` lets the client place and the server removes a refused block.

## 5. Translations

Keys follow `<topic>.orbitalis.<name>`. Families used here include `guide.orbitalis.*`, `research.orbitalis.tree.<id>`, `research.orbitalis.node.<id>` and `.desc`, `goals.orbitalis.tier.*`, `skilltree.orbitalis.*`, `engineering.orbitalis.*`, `design.orbitalis.*`, `launch.orbitalis.console.*`, `sequence.orbitalis.*`, `observatory.orbitalis.*`, `station.orbitalis.*`, `atlas.orbitalis.*`, `key.orbitalis.skill_tree`, `key.orbitalis.atlas`.

English and French are generated. `datagen/lang/EnUsLanguageProvider.java` and `FrFrLanguageProvider.java` are mirrored files (same keys in the same order) and write `src/generated/resources/assets/orbitalis/lang/en_us.json` and `fr_fr.json` when the `data` run executes (`./gradlew runData -Porbitalis.altBuild=true`). Never edit the generated JSON by hand.

The other 20 languages are hand-kept JSON in `src/main/resources/assets/orbitalis/lang`: de_de, de_at, de_ch, es_es, es_ar, es_cl, es_ec, es_mx, es_uy, es_ve, fr_ca, it_it, ja_jp, ko_kr, pl_pl, pt_br, pt_pt, ru_ru, uk_ua, zh_cn. Today all 22 files hold the same 2526 keys. Regional variants are near copies: de_at and de_ch equal de_de, fr_ca equals fr_fr, the Latin American Spanish files differ from es_es on 3 strings, pt_pt from pt_br on 9. No script in `tools/` generates them.

To add a key:

1. Add it to both providers at the same place, English in `EnUsLanguageProvider`, French in `FrFrLanguageProvider`.
2. Run the data generation and check the two generated files.
3. Add the translated string to each of the 20 JSON files, copying into the regional variants.
4. Check the screen in English and French: French strings are usually longer and must still fit.

## 6. Tests and previews

`client/dev/WorldPreview.java` builds a scene, opens screens and takes screenshots into `run/world_preview/screenshots`, then quits. Run it with `-Porbitalis.worldPreview=true`, pick shots with `-Porbitalis.previewOnly=name1,name2` and a world with `-Porbitalis.previewWorld=<name>` (use a throwaway copy of the test map). Screen shots include:

- Launch and rockets: `design_screen`, `design_custom`, `design_blocked`, `design_boosters`, `kit_screen`, `construction_screen`, `pad_screen`, `console_screen`, `console_gonogo`, `console_pad`, `console_fill`, `console_ignite`, `console_liftoff`, `console_flight`, `sequence_screen`, `flight_screen`, `tm_test_console_screen`.
- Orbit and station: `tracking_screen`, `tracking_screen_globe`, `tracking_screen_turned`, `tracking_screen_pole`, `observatory`, `observatory_eagle`, `catalogue_mars`, `catalogue_saturn`, `catalogue_orion`, `orbit_terminal_screen`, `tm_orbit_yard_screen`, `tm_helm_ready`, `tm_helm_charge`, `tm_helm_away`.
- Atlas and maps: `atlas_open`, `atlas_site`, `atlas_region`, `atlas_far`, `atlas_pad`, `atlas_turned`, `atlas_layers`, `atlas_flight`, `atlas_flight_arc`, `atlas_sky`, `atlas_sky_near`, `atlas_sky_rain`, `atlas_pins`, `atlas_pin_card`, `tablet_atlas`, `uplink_refused`, `uplink_atlas`, and the `iso_map_*` series.
- Other: `bench_screen`, `purge_screen`, `accumulator_screen`, `derrick_screen`, `mars_sabatier_screen`, `tm_accumulator_screen`, `part_tooltips` (via `TooltipSheetScreen`), and `guide_<id>` for shipyard, ship_jump, ship_ring, shuttle, exoplanets, warp_probes, launch, satellites, methane. Most have a matching `_closed` shot.

`client/dev/GuidePreview.java` runs with `-Porbitalis.guidePreview=true` (add `-Porbitalis.guideResearchOnly=true` to skip the chapters). It captures the index, two pages per chapter (`guide_NN_<id>_pageN.png`), three skill tree views (two captures each, the last one on the Goals tab) fed by a fake `ResearchSyncPayload`, then nine control screens (`screen_<n>_<page>.png`: tracking station, sequencer, console, prospecting, engineer, design, pad kit, elevator, launch pad) into `run/guide_preview/screenshots`.

Screens expose preview entry points: `GuideScreen.at` / `index`, `SkillTreeScreen.at`, `EngineerScreen.at`, `DesignScreen()`, `LaunchConsoleScreen.showView`, `TrackingStationScreen.setView`, `ObservatoryScreen.select`, `AtlasScreen.select` / `selectFirstPin`. Neither preview tool switches the game language, so set it before the run to capture French and English.

## 7. Gotchas

- No text may overlap another, in French or English. Use `Ui.fit`, `Ui.lines` or scrolling, never a smaller font.
- Font size stays constant (stated in the `Ui.fit` Javadoc). `Ui.big` at 2.0 is for large fixed values (mission clock, points, accumulator charge, guide title). Do not scale text by fractional factors. A few spots still do: `DesignScreen` tile titles and reach labels (0.75), `LaunchConsoleScreen` timeline labels (0.75) and dial captions (0.6), `SuitWorkbenchScreen` oxygen timer (`Ui.big` at 1.5). Item icons scaled by 0.75 or 1.5 are fine.
- Test layouts at 427x240, the smallest GUI size (1280x720 at GUI scale 3, or 1440p on auto scale). `UiMotion` divides window pixels by the scale and rounds down, then keeps a 4 px margin, so a Sized screen fits there only up to about 422x236. Design, SuitWorkbench, Shipyard and PadKit are taller, so `UiMotion` drops the GUI scale for them.
- `UiMotion` really changes the window GUI scale while a Sized screen is open. Do not cache the scale across screens.
- Tween state is keyed by position and size (14 bits per coordinate). Moving an element restarts its animation; two elements of the same kind on the same rectangle share one tween.
- `ScreenGuard` binds a `BlockScreen` to the block right-clicked in the previous 60 ticks (nothing when aboard a capsule). A screen opened from another keeps the same block. The inventory key closes `client.screen` screens unless an `EditBox` has focus.
- Some screens keep state in static fields between openings (`GuideScreen` chapter and view, `SkillTreeScreen` tab, scroll and selection, `EngineerScreen` category and selection). The preview helpers set these statics too.
- Interstellar chapters and the `orbital_shipyard` node are filtered when their classes load (`Features.interstellar()`, a startup setting), so toggling needs a restart.
- The client research copy is only for display; never trust it for a decision the server must make.

## 8. Open work and known limits

- `SkillTreeScreen` Javadoc and a comment in `OrbitalisClient` mention a research terminal, but no such block exists. The tree opens only with the K key.
- `EngineerScreen` Javadoc lists four rubrics; `EngineeringStudies.Category` has five (ARCHIVES was added).
- `ResearchMilestones` Javadoc says missions, science data and tests "will be added", yet flights, goals and test stands already pay points elsewhere. `AtlasTiles` Javadoc says observation satellites "will extend" the known radius, which `BASE_RADIUS` and `OBSERVER_REACH` already do.
- `ResearchNodes` still calls interstellar content "kept for a later version", although it is shown by default unless the startup setting hides it.
- `guide.orbitalis.next` and `guide.orbitalis.previous` exist in the lang files but no code uses them.
- `PadViewRenderer` is registered for the control centre view, but no screen submits its state; the console draws a 2D schematic (`extractSchematic`) and the `IsoMap` navigation map.
- The console's atlas button is only drawn when the tab row has room for it (`LaunchConsoleScreen.extractView`).
- Open tickets for this part use the GitHub label `area: interface`.
