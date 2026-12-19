# Orbitalis

**From the first steel ingot to another galaxy.** Orbitalis is a NeoForge mod for Minecraft: build a space industry, a spaceport and modular rockets, launch satellites and probes, assemble stations in orbit, land on the Moon, Mars, Titan and Europa, then build an interstellar ship and jump to other stars.

*Version 0.11.1 (beta)*

## At a glance

It all starts on the ground, with ores and a foundry. Step by step, your industry produces the steel, alloys and propellants you need to fly. Rockets are designed stage by stage on the design computer, then built block by block on a launch pad from a ghost plan. Flight follows real physics (thrust, mass, drag, delta-v), and every mission earns research points that unlock what comes next.

**Industry**
- Titanium, aluminum and lithium ores; steel and alloys.
- Combustion generator, arc foundry, rolling mill; energy cables, pipes and data cables.
- Accumulators in four generations (plug-and-play energy storage, up to 64 million FE).
- Drill rig (a tower that grows to drill wider and deeper, ore or full-chunk mining with block replacement, water cooling, core samples and satellite prospecting), water pump, electrolyzer, cryogenic liquefier, RP-1 refinery, Sabatier reactor, helium-3 extractor; modular and cryogenic tanks.
- Fusion reactor and Casimir chamber.

**Spaceport and rockets**
- Spaceports to discover in the world, intact or abandoned.
- Launch pads in three sizes (5×5, 9×9, 11×11): service tower, umbilical arms, deluge, fuel ports, launch console, mission displays.
- Design computer with a stage editor, side boosters, rocket construction site.
- Kerosene, hydrogen, methane, solid, nuclear thermal, ion, solar sail and fusion engines.

**Orbit and crewed flight**
- Satellites (weather, observation, telecommunications, navigation), space telescope, tracking station and observatory.
- Multi-seat capsules, atmospheric reentry, parachutes.
- Spacesuits and their modules; orbital stations built module by module.

**Exploration**
- The Moon, Mars, Titan (methane lakes, rotor drone) and Europa (ice under radiation, cryobot).
- Rovers, in-situ resource drills, planetary bases.

**Interstellar**
- An orbital shipyard and an interstellar ship built block by block: warp core, spinning ring for gravity, hibernation pods, greenhouse, bridge.
- Warp jumps to Proxima b, TRAPPIST-1 e and Kepler-452b, and a galactic jump to Tarantula b in the Large Magellanic Cloud.
- A shuttle to land on each world, warp probes, and galaxies to discover at the observatory.

**Progression**
- A research tree across nine fields, goals and milestones.
- An illustrated in-game manual with animated scenes.

## Compatibility

| | |
|---|---|
| Minecraft | 26.2 |
| NeoForge | 26.2.0.88 or newer |
| Java | 25 |
| Required dependencies | none besides NeoForge |
| JEI | optional: shows machine recipes |
| Multiplayer | yes, on dedicated servers; install the mod on the server and on every client |

Tested with Sodium and Iris (shaders).

**Languages:** English, French, German, Spanish, Italian, Portuguese, Russian, Polish, Ukrainian, Simplified Chinese, Japanese and Korean, regional variants included.

## Installation

1. Install NeoForge 26.2.0.88 or newer for Minecraft 26.2.
2. Drop `orbitalis-0.11.1.jar` into your `mods` folder.
3. Optional: add JEI to browse recipes.

In game, open the Orbitalis manual: it walks you from the first ore all the way to orbit. The research tree opens with the **K** key.

## Settings

- **Gameplay** (realism, failures, propellant boil-off, accident damage, satellite lifetime…): in the world's server configuration.
- **Display** (units, particle density): in the client configuration.
- **Interstellar travel**: shown by default. To hide it, set `hide_interstellar = true` in `config/orbitalis-startup.toml`, then restart the game. On a server, use the same setting on the server and on every client.

## Building from source

You need JDK 25.

```
./gradlew build                # builds the mod into build/libs
./gradlew runClient            # starts a development client
./gradlew runGameTestServer    # runs the automated in-game tests
./gradlew runData              # regenerates the resources in src/generated
```

Models, textures and sounds are produced by the Python scripts in `tools/`.

The developer docs in [docs/](docs/README.md) describe each part of the mod: where its code lives, how it works, and how
it is tested. Open work is tracked in the issues, one `area:` label per part.

## License

All rights reserved © Azzukashi. See [LICENSE](LICENSE).
