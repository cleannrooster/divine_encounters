# Divine Encounters on Boss Blueprint API

Both bosses fight on Boss Blueprint API. Every one of the nineteen attacks they throw resolves its
danger volume, draws its telegraph and its slash, and claims its victims through
`DatapackAttackExecutions`; the mod's own `AttackGeometry` is no longer consulted at runtime.

It got there in two steps. A fit study first put all nineteen through the API as it stood and found
fourteen that fitted and five that did not; the API then grew to meet the five. **All nineteen now
reproduce the geometry `VisageAttacks` and `MaliceAttacks` author exactly** — 0.00% disagreement on
the danger volume and 0.00% tick for tick, measured rather than asserted.

## Where the line falls

**Boss Blueprint owns the attack's space.** The danger volume, the wind-up cage, the slash, and
which victims are claimed in what order. There is no second hit test in this mod to disagree with
the one the player is looking at, which is the property the whole exercise was for.

**Divine Encounters owns everything else.** Which attack to throw and when, phase timing for sounds
and animation, the advance and the lift, the tracking clamp, damage, armour pierce, directional
knockback, the impact cue, the room's reaction, and the definition's lifecycle hooks.

The geometry lives in
[`blueprint/BlueprintAttacks`](../common/src/main/java/com/cleannrooster/divineencounters/blueprint/BlueprintAttacks.java)
as templates authored at scale 1.0, resolved against the live creature by
[`combat/AttackExecution`](../common/src/main/java/com/cleannrooster/divineencounters/combat/AttackExecution.java)
the moment a swing commits. Controllers did not change: they still call `attacks().start(...)`.

## Result

| Attack | Boss | Mod shape | Blueprint form |
|---|---|---|---|
| Wing Sweep | War | `HORIZONTAL_ARC` | `DirectionalSweep`, `FORCEFUL` |
| Sundering Sweep | War | `HORIZONTAL_ARC` | `DirectionalSweep`, `FORCEFUL` |
| Descending Cut | War | `DIAGONAL_ARC` | `DirectionalSweep`, rolled 68° |
| Pressing Advance | War | `FRONTAL_CONE` | `DirectionalSweep`, one active tick |
| Lance Thrust | War | `THRUST_LANE` | `Lane`, `EXTENDING`, `LUNGE` |
| Heaven's Divide | War | `THRUST_LANE` | `Lane`, `EXTENDING`, rolled 78° |
| Valkyrie's Passage | War | `CHARGE_PATH` | `Lane`, `WHOLE`, following |
| Transition Pass | War | `CHARGE_PATH` | `Lane`, `WHOLE`, following |
| Judgment Fall (impact) | War | `RADIAL_IMPACT` | `SphericalPulse` |
| Hooking Swipe | Malice | `HORIZONTAL_ARC` | `DirectionalSweep` |
| Raking Backhand | Malice | `HORIZONTAL_ARC` | `DirectionalSweep` |
| Black Sweep | Malice | `HORIZONTAL_ARC` | `DirectionalSweep` |
| Crescent of Spite | Malice | `HORIZONTAL_ARC` | `DirectionalSweep` |
| Needle Thrust | Malice | `THRUST_LANE` | `Lane`, `EXTENDING` |
| Backbite | Malice | `THRUST_LANE` | `Lane`, `EXTENDING`, rolled 20° |
| Horn Rush | Malice | `CHARGE_PATH` | `Lane`, `WHOLE`, following |
| Low Pounce | Malice | `RADIAL_IMPACT` | `SphericalPulse` |
| Grudge | Malice | `RADIAL_IMPACT` | `SphericalPulse` |
| Pounce Strike | Malice | `RADIAL_IMPACT` | `SphericalPulse` |

## Measured, not asserted

`./gradlew :common:blueprintCheck` puts the mod's authored geometry and the volume the bosses now
fight on over the same grid and counts where they disagree, as a share of the union of the two.
Points, not player boxes, for the strict columns: the two approximate "does this box overlap"
differently — the mod pads a centre test by the victim's half-extent, the API intersects the real
box — and that difference is a fraction of a block at the skin, not the claim under test.

This is the regression test now, not a study. `AttackGeometry` is no longer the runtime authority,
so nothing else would notice a retuned number in `VisageAttacks` drifting away from the volume the
fight actually uses.

```
attack                       volume     per-tick   player-box
wing_sweep                    0.00%        0.00%        1.00%
sundering_sweep               0.00%        0.00%        0.44%
hooking_swipe                 0.00%        0.00%        1.68%
raking_backhand               0.00%        0.00%        1.40%
black_sweep                   0.00%        0.00%        1.19%
crescent_of_spite             0.00%        0.00%        0.94%
pressing_advance              0.00%        0.00%        4.23%
descending_cut                0.00%        0.00%        6.77%
lance_thrust                  0.00%        0.00%        0.00%
needle_thrust                 0.00%        0.00%        0.00%
backbite                      0.00%        0.00%       11.68%
heavens_divide                0.00%        0.00%        1.79%
valkyries_passage             0.00%        0.00%        0.00%
transition_pass               0.00%        0.00%        0.00%
horn_rush                     0.00%        0.00%        0.00%
judgment_fall_impact          0.00%        0.00%        0.00%
low_pounce                    0.00%        0.00%        0.00%
grudge                        0.00%        0.00%        0.00%
pounce_strike                 0.00%        0.00%        0.00%
```

The player-box column is the only one with anything in it, and it is the padding shell rather than a
shape difference. It is largest exactly where you would expect: on the two rolled corridors and the
rolled arc, where both systems stop being analytical — the mod pads a centre test, the API samples
the box's corners and faces — and on the shallowest volumes, where a 1.8-block-tall box is a bigger
fraction of the shape. Backbite's 11.68% is a 1.5-wide corridor rolled twenty degrees, which is the
thinnest, most tilted thing in the mod.

## What the API grew

Five attacks had no expressible form in the first pass. Each gap turned out to have a second
consumer in `rpg-minibosses`, which is what justified closing it rather than working around it.

**A progress curve on the sweep.** `SweepVolume` divided its arc linearly across the active window
whatever the swing was doing, so a `FORCEFUL` cleave had **84%** of its per-tick danger set on the
wrong tick — identical volume, identical duration, different blade. `SweepProgressCurve` applies at
the single point where a progress value becomes an angle, which is shared by the containment test,
the box intersection, and the ribbon sampler; a curved swing therefore moves its hit volume and its
drawn arc together by construction. Wing Sweep and Sundering Sweep went from 84% and 89% to 0.00%.

**A roll angle on the attack frame.** `AttackFrame` could pitch — rotate the swing plane about the
horizontal right axis — but not roll it about the facing, and roll is what makes a diagonal.
Descending Cut has no approximation: a level band wide enough to cover what a 68° diagonal reaches
at its ends also fills in the pocket underneath it, and ducking a descending cut is the whole point
of one. One field on the frame retired both `DIAGONAL_ARC` and `VERTICAL_ARC`.

**A rectangular `LaneVolume`.** The four thrusts needed a corridor: constant width from the wielder's
hand to the point, with a dangerous end that advances across the active window. `BreathVolume` is a
tapering cone of circular cross-section, which is neither. `LaneVolume` is the sibling of
`SweepVolume` — five numbers, same origin, same tilt behaviour — where a width replaces an angle, and
its box test is an exact separating-axis test rather than a sampled one. `LaneTravel.EXTENDING`
supplies the advance.

The same volume also fixed the charges, which had been substituted with a following `CircularField`
at a **21%** corner loss — the share an inscribed cylinder gives up inside the square prism the mod's
padded box actually is. `LaneTravel.WHOLE` with `LaneVolume.carried(...)` is that prism, and it
covers the ground crossed since the previous tick as well, so a charge cannot tunnel at speed the way
one disc per tick could.

**Lifecycle callbacks.** `AttackHitReceiver` reported the one event a boss can least rely on: an
attack that misses delivers no hits at all. Black Sweep drags the light down as it lands and Judgment
Fall reacts on impact, and both are declared as `onActiveStart` — a moment, not a victim.
`AttackLifecycleReceiver` fires once on each phase transition and always closes with `FINISHED`,
whether the attack ran out or was cancelled.

**An anchor mode.** `followSourceEntity` was a boolean that could say "re-derive from the owner every
tick" or "use this position", and the mod does neither: it resolves the origin once, on the first
wind-up tick, from the creature's body, and then freezes it. That is why stepping out of a committed
swing works. `AttackAnchor.FROZEN_AT_COMMIT` is that third answer, and every sweep and thrust replica
uses it.

**Volume scaling and configured particles.** `scaled(double)` on every volume record, because a
definition is immutable and both bosses run at a scale attribute; and
`DatapackAttackVisual.of(effect, ...)` takes a fully configured `ParticleOptions` rather than only a
parameterless type, so a mod's tinted particle arrives with its colour.

## What the bosses do with it

Two behaviours are built on the API rather than merely running through it.

**They look before they swing.** `TerrainClearance` measures every candidate attack against the
world through `AttackClearance`, at the aim it wanted and at shallower ones, and reweights the choice
by how much of each would land in open air. A cramped attack loses to a clear one; a swing driven at
somebody below simply measures worse than the shallow one and loses, which is how a boss stops
burying its blade in the floor without anything having to know what a floor is.

If nothing fits, it declines the cycle and goes looking for better ground — for three decisions.
After that it swings with whatever fits best, however badly, because a boss that can be paced
indefinitely in a corner is a worse outcome than one that occasionally clips a wall. `terrainCheck`
pins all of that: the bias, the refusal, and the bound.

**They have an answer to cover.** Judgment's Reach and Spite's Reach are lobbed bolts, thrown when
terrain has taken a boss's reach away. They arc deliberately — a flat bolt would be stopped by the
same wall that stopped the sweep, which would be no answer at all — and detonate where they land,
through `BlueprintStrike`, as an ordinary registered attack run at the point of impact. The blast
therefore carries the same telegraph, geometry, damage and knockback rules as everything else either
boss does, and is measured in `blueprintCheck` alongside them.

The counterplay changes rather than disappearing: turtling stops being free, and moving becomes the
thing that saves you. Neither bolt needed a model, a texture or a sound file — the projectile is its
own particle trail in its boss's colour, and the detonation reuses the impact cues already there.

## Known consequences

**Attack particles are gone, for now.** The mod's client-side emitter retired with its renderer, and
Boss Blueprint only emits particles for the breath families — a sweep, a lane or a nova is drawn as
ribbons alone, even though each one carries a `DatapackAttackVisual` with a particle that reads as
though it were used. The attacks are correct and readable; they are barer than they were. The fix
belongs on the API side, in `DatapackAttackExecutions.spawnBreathParticles`, which returns early for
every family that is not breath.

**`SlashProfile` is authored data nothing reads.** Every attack still states the look it wants and
nothing consumes it. Kept rather than stripped because re-attaching it to the API's ribbon
appearance is a smaller job than re-deriving it; editing those numbers changes nothing on screen
today.

**Scale resolves live, and that is new.** Templates are authored at 1.0 and scaled against
`attacker.getScale()` at the moment of the swing, so retuning `visage_of_war.scale` moves the real
danger volume the way it always did. The study's baked-at-default definitions would not have.

**Tilted volumes are sampled, not intersected.** A pitched or rolled sweep, and a rolled lane, take a
27-point sample of the victim box rather than an analytical test. It errs toward missing a graze
rather than inventing a hit, and it is where the whole player-box column comes from. It was a rare
path before roll existed; it is now every diagonal in the mod.

**Radial timing differs by a tick or two.** The mod resolves a radial impact once, as the active
window opens, and never looks again. A spherical pulse threatens for its whole active window and
claims each victim once, so a player who steps into the radius on active tick two is hit by the
replica and not by the original. Every impact here authors three or four active ticks.

**Damage, knockback, sound and animation stay here.** Correctly, and the API says so. Worth stating
only because it means an attack whose geometry transferred perfectly still needs `AttackDamage`,
`SoundProfile` and the GeckoLib clip on this side — what moved is the geometry and the timing, not
the attack.

**Two clocks, one tick apart.** The mod's phase machine still runs, because sounds, animation and
motion are applied inside the entity's AI step and the API ticks at the end of the server tick. Both
are driven from the same authored `AttackTiming`, so they cannot drift; the swing cue leads first
contact by one tick, which is the direction that sounds right anyway.

## Build wiring

Boss Blueprint API is a sibling checkout, not a published artifact, so it is consumed from the local
Maven repository. Publish it first:

```bash
cd ../BossBlueprintAPI && ./gradlew publishToMavenLocal
```

`common` compiles against the Fabric variant for API access only (the same arrangement GeckoLib
already uses here) and each platform depends on its own; `mavenLocal()` is scoped to the
`com.cleannrooster.bossblueprint` group so it cannot shadow anything else.

Two things worth knowing:

**It is republished under the same version every time,** and two caches sit in the way: Gradle's
module cache and Loom's own copy of the jar remapped into this project's namespace. Neither
`changing = true` nor a zero-second cache window reliably invalidates the second one for a fixed
version out of mavenLocal, and the failure is silent and misleading — the mod compiles and runs
against an older API, and the errors read as though the API were missing methods it plainly has, or
as though a bug fixed an hour ago had come back. It cost a debugging session before it was
understood.

The root `build.gradle` now compares timestamps at configuration time and drops the stale remap
itself, printing a line when it does. Nothing manual is needed, and `--refresh-dependencies` is
still the wrong tool: it re-remaps Minecraft and every other dependency along with the one you want.

**The game instance is a third copy.** Boss Blueprint API ships as its own mod jar, so rebuilding
this mod does not update it — after changing the API, copy
`BossBlueprintAPI/fabric/build/libs/boss-blueprint-api-fabric-*.jar` (or the NeoForge one) into the
instance's mods folder as well, or the client keeps running the old geometry.

**Boss Blueprint API is authored against Yarn mappings and this mod against Mojmaps + Parchment.**
That works, and for a specific reason: its published jars are remapped to intermediary, so Loom
re-maps them into this project's namespace on the way in. In this codebase its API reads as
`ResourceLocation`, `Vec3`, `Vec2`, `ServerLevel`, `AABB`. Its own documentation names those
`Identifier`, `Vec3d`, `Vec2f`, `ServerWorld` and `Box`; the docs and the types you actually get do
not match, and `Vec2` still carries pitch in `x` and yaw in `y`.
