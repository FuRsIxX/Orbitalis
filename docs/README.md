# Orbitalis developer docs

One document per part of the mod. Each one says what the part does, where its code lives, how the main flows work, what
it saves and sends over the network, which assets and generators it relies on, which tests and preview scenes cover it,
and the pitfalls to keep in mind.

| Part | Document | Main code | Issue label |
| --- | --- | --- | --- |
| Launch site, rocket design, launch sequence, trajectory | [spaceport-and-rockets.md](spaceport-and-rockets.md) | `phase1/spaceport`, `phase1/rocket` | `area: launch` |
| Crewed flight, passage to space, docking, return | [flight-and-return.md](flight-and-return.md) | `phase2/flight`, flight classes in `client/` | `area: flight` |
| Space station, suits, survival rules | [station-and-survival.md](station-and-survival.md) | `phase2/station`, `phase2/survival` | `area: station` |
| Planets, probes, rovers, interstellar ship and warp | [exploration-and-interstellar.md](exploration-and-interstellar.md) | `phase3/*` | `area: exploration` |
| Machines, propellants, energy, satellites | [industry-and-resources.md](industry-and-resources.md) | `phase1/fuel`, `machines`, `power`, `conduit`, `quarry`, `satellite` | `area: industry` |
| Screens, flight HUD, manual, research, atlas | [interfaces.md](interfaces.md) | `client/screen`, `client/guide`, `core/research`, `core/atlas` | `area: interface` |
| Renderers, particles, models, textures, sounds | [rendering-and-assets.md](rendering-and-assets.md) | `client/render`, `client/particle`, `tools/` | `area: rendering` |
| Entry points, registries, build, tests, previews, test map | [core-build-and-tests.md](core-build-and-tests.md) | `core/*`, `datagen`, `gametest`, `client/dev` | `area: core` |

Paths in the table are under `src/main/java/com/orbitalis`. Ports to other Minecraft versions live on their own branches
(`mc/1.21.1`) and use the `area: port` label.

## Working on a part

1. Read the part's document and its open issues: `gh issue list --label "area: launch"` (or the label of your part).
2. Build into the alternate folder so a running game client is never disturbed: every Gradle command takes
   `-Porbitalis.altBuild=true`. See [core-build-and-tests.md](core-build-and-tests.md) for the full list of tasks.
3. Run the game tests (`runGameTestServer`) and, for anything visible, a preview capture on a throwaway copy of the test map.
4. Give every new feature a place on the test map (`core/world/TestMap.java`).
5. Note the change in `CHANGELOG.md` (French, in the "prochaine version" section), and update the part's document when
   the way it works changes.

Code comments and identifiers are mostly in French. In-game texts exist in 22 lang files: French and English come from
the datagen providers, the 20 others are kept by hand (see [interfaces.md](interfaces.md), section on translations).
