# Anthology

A library mod for Minecraft 1.20.1 (Forge), 1.21.1, and 26.1, 26.3, and 26.4 (NeoForge and Fabric) with the engine systems behind
[Antarchy](https://www.curseforge.com/minecraft/mc-mods/antarchy), so other mods can use them:

- **Gravity:** flip any entity's gravity, with smooth camera, movement, collision and projectile handling
- **Time dilation:** slow down or speed up entities, in fields or per entity
- **Beams:** a server-driven beam with path and impact damage and optional terrain destruction
- **Multipart entities:** extra hitboxes for big mobs, with damage multipliers per part
- **Legs:** feet that plant on uneven ground and a body that tilts to follow them, with a GeckoLib adapter
- **Boss toolkit:** telegraphed ground marks, arena floor scans with a fairness check, scripted motion paths and
  budgeted terrain carving
- **Turning slabs:** boxes of real blocks that turn over with everything standing on them, or hold as walls and hatches
- **See-through portals:** linked portal pairs you can walk, ride and shoot through, and see through live
- **Camera shake:** proximity and impact shakes, synced from the server
- **Cross-dimension travel:** safe-landing teleports between dimensions

On its own it adds three effects (Inverted, Dilated, Contracted), the
time-dilation field entity, and the `/gravity`, `/timedilation` and `/anthology slab` commands. Everything else does nothing until a mod uses it.

### Where to register hooks

Hooks are plain static registries (thread-safe lists). Register them once during mod construction or common
setup. Register client hooks (anything in a `.client` package) only on the client.

### Calling side

All state changes are **server-side**. Anthology syncs gravity, time rates, fields and camera shakes to the
clients that track an entity, including players who start tracking it later.

## Gravity

Package `com.craisinlord.anthology.gravity`.

```java
GravityApi.setGravityDirection(entity, GravityDirection.UP, new GravityTransition(8));
GravityApi.setForcedGravityDirection(player, GravityDirection.UP);
GravityApi.clearForcedGravity(player);
boolean upsideDown = GravityApi.isGravityInverted(entity);
```

- **`GravityDirection`:** `DOWN` or `UP`.
- **`GravityTransition`:** how many ticks the camera and body take to rotate. `GravityTransition.INSTANT` skips
  the animation.
- **Forced gravity:** wins over regions and effects until you clear it. Use it for scripted flips.
- **Vectors:** `getWorldVelocity`/`setWorldVelocity` read and write motion in world space, whichever way the
  entity is facing.
- **Eye and aim helpers:** `getEyeOffset`, `eyeY` and the `rangedBodyTarget*`/`rangedEyeTarget*` helpers fix
  your mob AI's aim when its target is inverted.

What's handled for you while inverted:

- Movement, jumping, falling and fall damage.
- Bounding boxes, eye height and camera rotation.
- Pathfinding, riding, minecarts and buckets.
- Bubble columns and explosions.
- Arrows, thrown projectiles and crossbows.
- Item drops.
- Compatibility with Alex's Caves, Ars Nouveau, Iron's Spells and Scorched Guns, each loaded only when that mod
  is installed.

The **`anthology:inverted`** effect flips the entity while it lasts.

### Hooks (`GravityHooks`)

| Hook | Use |
| --- | --- |
| `addInvertedRegion(Predicate<Entity>)` | Areas where gravity points up, such as Antarchy's Underside below a set Y. Projectiles and items in the region fall upward too. |
| `addInvertedFluid(Predicate<FluidState>)` | Fluids that push upward. |
| `addLoadListener(Consumer<Entity>)` | Runs when an entity's saved gravity loads. Use it to clean up stale state. |
| `addCameraRollSource(CameraRollSource)` | Adds camera roll, in degrees, each frame. Client only. |

Ops can run `/gravity get|set <targets> up|down` and `/gravity clear <targets>` (permission level 2).

## Time dilation

Package `com.craisinlord.anthology.time`. A rate of `1.0` is normal speed: `0.25` is quarter speed and `2.0` is
double speed. Field rates run from `0.05` to `3.0`. Personal rates can go up to `20.0`.

```java
TimeDilationFieldEntity field = TimeDilationApi.createField(level, center, 8.0, 0.25, 200);
TimeDilationApi.createAttachedField(level, boss, 10.0, 0.3, 400);
TimeDilationApi.setPersonalRate(player, "mymod:haste", 1.5);
TimeDilationApi.clearPersonalRate(player, "mymod:haste");
double rate = TimeDilationApi.getRate(entity);
```

- **Fields:** sphere-shaped and visible (pass `visual = false` to hide them), with a soft edge. They scale
  everything inside, including movement, AI, animations, attack cooldowns, projectiles, item and arrow despawn
  timers, and sound pitch on the client.
- **Owner-anchored fields:** `field.configureOwnerAnchored(owner)` makes the field follow its owner and leave the
  owner unaffected.
- **Personal rates:** kept per source ID, so different features don't overwrite each other. Setting a rate of
  `1.0` removes it. `setRateCeiling` caps an entity's rate.
- **Your own timers:** use `consumeTick(entity, "key")` or `consumeTicks` each tick, and run your logic only
  when it says a tick passed. `scaleCooldownTicks` stretches a cooldown by the entity's rate.
- **Immunity:** add entity types to the `#anthology:time_dilation_immune` tag.
- **Effects:** `anthology:dilated` slows the entity and `anthology:contracted` speeds it up.

### Hooks (`TimeDilationHooks`)

| Hook | Use |
| --- | --- |
| `addRateSource(RateSource)` | Adds a rate from your own state. Antarchy's Temporal Tuner uses this. |
| `addTrackedPredicate(Predicate<Entity>)` | Tracks extra entities for rate syncing. |
| `addFieldExclusion(FieldExclusion)` | Keeps certain entities out of certain fields. |
| `addChronosphereLevelSource(ToIntFunction<LivingEntity>)` | Supplies an armor or enchantment level that grants a personal field. |

Implement **`TimeDilationAnchor`** on an entity to choose where a field attached to it is centred.

Ops can run these commands (permission level 2):
- `/timedilation create <center> <radius> <rate> <durationTicks>` creates a field at a position.
- `/timedilation create_here <radius> <rate> <durationTicks>` creates one where you stand.
- `/timedilation list` lists fields.
- `/timedilation clear` removes them.

A duration of `-1` lasts until cleared. Command rates run from `0.05` to `1.0`.

## Beams

Package `com.craisinlord.anthology.beam`. A `BeamController` belongs to one living entity and is ticked on both
sides.

```java
private final BeamController beam = new BeamController(this);

beam.start(eyePos, targetPos, settings.durationTicks());

beam.tick(eyePos, getLookAngle(), target, SETTINGS, BeamTerrainMode.DESTROY, end -> this.entityData.set(BEAM_END, ...));
```

- **`BeamSettings`:** a record holding range, how fast the beam tracks its target, travel time, path and impact
  damage radii, damage, knockback, and terrain settings (interval, radii, mutations per tick, chances, max block
  resistance). It also has a line-of-sight flag.
- **`BeamTerrainMode`:** `NONE`, `DESTROY`, or `BUILD_ICE`. Terrain is only changed when the `mobGriefing`
  gamerule is on.
- **Damage:** samples the whole beam line. A target is hit when any part of its hitbox is within the radius, so
  very large mobs take hits wherever you aim.
- **Syncing:** the callback receives the end point each tick (or `null` when the beam stops). Sync it to clients
  however you render.
- **`BeamOwner`:** implement it to scale damage (`scaleBeamDamage`) and pick who can be hit (`canBeamDamage`).
  Owners never hit themselves or their allies. Mobs never hit their own type.
- **Rendering:** `beam.client.BeamRenderTypes` has the additive render types Antarchy draws its beams with.

## Multipart entities

Package `com.craisinlord.anthology.multipart`. Implement `MultipartEntityOwner` on your entity and keep the parts
array in a field:

```java
public class Colossus extends Monster implements MultipartEntityOwner {
    private static final MultipartLayout LAYOUT = () -> new MultipartPartDefinition[] {
            new MultipartPartDefinition("head", 3.0F, 3.0F, 2.0F, 4.0D, 8.0D, 0.0D, true),
            new MultipartPartDefinition("tail", 2.0F, 2.0F, 0.5F, -6.0D, 1.0D, 0.0D, false)
    };
    private Entity[] parts;

    public MultipartLayout anthology$getMultipartLayout() { return LAYOUT; }
    public Entity[] anthology$getMultipartParts() { return this.parts; }
    public void anthology$setMultipartParts(Entity[] parts) { this.parts = parts; }
}
```

- **Part definition:** name, width, height, damage multiplier, then forward, vertical and sideways offsets in
  the entity's own frame. The last value turns on collision.
- **Lifecycle:** Anthology spawns parts with the entity, moves them every tick (following yaw and gravity) and
  removes them with it.
- **Hits:** a hit on a part calls `anthology$hurtMultipartPart` with the damage already multiplied. The default
  forwards it to the entity's own `hurt`. Override it for weak points or armour.
- **Interaction:** works the same way through `anthology$interactMultipartPart`.
- **Loaders:** NeoForge uses `PartEntity`. Fabric uses a real `anthology:multipart_part` entity. Client hits are
  checked on the server before they're applied.
- **Passable parts:** implement `PassableParts` on the owner and its parts stop blocking movement while still
  taking hits.

## Legs

Package `com.craisinlord.anthology.legs`. Describe the legs once per entity type, give each entity a
`LegPlanter`, and pose the model from it every frame. It all runs on the client; the server never sees the feet.

```java
public static final LegRig LEGS = LegRig.builder()
        .leg(new LegDefinition("front_right", new Vec3(2.0D, 0.0D, 1.5D), 0.8D, 6, 0.4D, 0))
        .leg(new LegDefinition("front_left", new Vec3(-2.0D, 0.0D, 1.5D), 0.8D, 6, 0.4D, 1))
        // ...one per leg
        .tilt(15.0F, 15.0F, 0.25F)
        .probe(1.5D, 3.0D)
        .build();

private final LegPlanter legs = new LegPlanter(LEGS);

public void tick() {
    super.tick();
    if (this.level().isClientSide) {
        this.legs.tick(this, this.yBodyRot);
    }
}
```

- **Leg definition:** a name, the foot's rest spot (right, up and ahead of the entity, in blocks at scale 1), how
  far the planted foot may fall behind it before stepping, the step's length in ticks, its lift, and a gait group.
  Legs in one group step together and groups take turns, so two groups of three make an insect's tripod walk.
- **Planting:** each tick a foot's rest spot is dropped onto the ground below it (looking `probe` blocks up and
  down, so steps and slopes work). A planted foot stays put in the world until that spot is a stride away, then it
  steps to where the spot will be when the step lands. Over a drop with no ground in reach, it keeps its rest
  height. Entity scale is handled for you.
- **Tilt:** the body tips and leans to a plane fitted through the planted feet, up to the rig's limits, and rises
  or sinks to match. It eases there at the rig's smoothing rate.
- **Control:** `setLocked(true)` keeps every foot where it is (a creature bracing itself). `reset()` puts the feet
  straight back on their rest spots, for after a teleport or a scripted move. Big jumps reset on their own.
- **Reading it:** `pose(entity, bodyYaw, partialTick)` returns a `LegPose`: each foot in the entity's own frame,
  plus pitch, roll and lift. `LegPose.rest(rig)` is the same thing on flat ground.
- **`TwoBoneIk`:** the solver underneath, free to use on its own. Give it a hip, knee and foot as they sit in the
  bind pose, a target and a pole for the knee, and it returns the hip and knee rotations as quaternions.

### With GeckoLib

`com.craisinlord.anthology.legs.geckolib.GeoLegRig` puts a `LegPose` onto a GeckoLib model. Only load it if your
mod already depends on GeckoLib.

```java
private static final GeoLegRig RIG = new GeoLegRig("body", List.of(
        new GeoLegRig.Chain("right_front_leg", "right_front_leg2", "right_front_foot"),
        new GeoLegRig.Chain("left_front_leg", "left_front_leg2", "left_front_foot")));

@Override
public void setCustomAnimations(Spider animatable, long instanceId, AnimationState<Spider> state) {
    float partialTick = state.getPartialTick();
    float yaw = Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot);
    RIG.apply(this, animatable.legs().pose(animatable, yaw, partialTick), 1.0F);
}
```

- **Chains:** hip, knee and a foot bone at the tip of each leg, in the same order as the rig. Lengths come from
  the bones' pivots, so the bind pose can point the leg any way. Knees bend up unless you pass another pole.
- **The animation still counts.** The weight blends between the clip's leg rotations and the solve. Whatever a
  clip does to a foot bone's position is added to that foot's target, so a stomp or a raised claw still plays.
- **Root bone:** gets the pitch, roll and lift. Put the hips inside it.
- **Leftovers:** the bones it touches are reset to the animation's values before the next frame, so nothing builds
  up between frames.
- **GeckoLib 5 (26.x):** bones can't be edited in place, so the call is `RIG.apply(snapshots, pose, weight)` with the
  frame's `BoneSnapshots`, from your renderer's `adjustModelBonesForRender`. Carry the `LegPose` in your render state.

## Boss toolkit

Packages `com.craisinlord.anthology.boss`, `boss.ground` and `boss.client`.

### Ground marks

A `GroundMark` is a telegraph drawn on the floor: it fades in at `show`, fills up and hits at `strike`.

```java
long now = BossClock.now(level);
GroundMark slam = GroundMark.circle(impact, 6.0D, now, now + 20L);
GroundMark charge = GroundMark.lane(boss.position(), yaw, 2.5D, 24.0D, now, now + 16L, 0.0D);
GroundMark tracker = GroundMark.aimCircle(target.getId(), 4.0D, now, now + 30L);
```

- **Shapes:** `circle`, `band`, `lane`, `ring`, `acidRing`, `shadow`, `trap`, `sweep` and `wedge`, plus `aimCircle`,
  `aimLane` and `prize`, which follow an entity until `locked`.
- **Drawing:** implement `GroundMarkSource` on the entity and return its live marks from `groundMarks()`. Sync the
  list to clients yourself; `GroundMarks.save`/`load` turn it into NBT. Anthology draws every loaded source's marks
  on the floor under them, upside down too, with a shader that falls back to plain quads under Iris.
- **Hits:** `contains`, `containsAt` and `covers` test a position against the mark, with `PLAYER_PADDING` for a
  player's width.
- **Time:** use `BossClock.now(level)` for mark times on both sides. The client clock stays in step with the server.

### Fight floor and fairness

```java
FightFloor floor = FightFloor.scan(level, boss.position());
boolean fair = EscapePlanner.staysFair(floor, marksBefore, marksAfter, player.getX(), player.getZ(), now);
```

- **`FightFloor`:** scans standable ground within 30 blocks of a center, flood-filled from the middle. It answers
  `open`, `height`, `onGround`, `reach`, `openSky` and `nearestOpen`.
- **`EscapePlanner`:** steps a player across the floor over time and checks they can still get clear of every
  mark. Use `staysFair` before adding an attack and drop the attack when it returns false.
- **`GroundSurface`:** the floor or ceiling height of one column, as the marks and floor see it.

### Motion paths

```java
MotionPath leap = MotionPath.from(now, boss.position())
        .arc(20.0D, landing, MotionPath.Ease.OUT, 6.0D)
        .build();
Vec3 at = leap.at(BossClock.now(level) + partialTick);
```

Keyframed positions with `LINEAR`, `SMOOTH`, `IN` or `OUT` easing and optional arcs. Key ticks count from the
start time; `at` takes an absolute time. Saved with `save`/`load`, for moves that must land exactly where they
were telegraphed.

### Terrain carving

```java
RingBreaker carve = RingBreaker.court(center, 34.0D, 12);
carve.tick(serverLevel);
```

`court` clears a cylinder and `crater` a bowl, a budgeted number of blocks per tick. Blocks on the edge of the cut
get neighbour updates, so fluids flow in and sand falls. Columns in unloaded chunks are retried for a few
seconds. Save it with `save`/`load`.

### Damage

`BossArmor.soften(level, victim, source, damage)` raises a hit so the share armour and protection let through is
square-rooted: a hit armour would cut to 25% lands at 50%. Bosses stay dangerous to fully geared players without
ignoring armour.

## Turning slabs

Package `com.craisinlord.anthology.slab`. A turning slab lifts a box of blocks out of the world, turns it, and puts the
blocks back.

```java
TurningSlabSpec spec = new TurningSlabSpec(minCorner, 7, 2, 7, TurningSlabSpec.Axis.X, true);
TurningSlabs.turn(level, spec, 180.0F, 40, Ease.SMOOTH);

TurningSlabSpec hatch = new TurningSlabSpec(minCorner, 5, 1, 5, TurningSlabSpec.Axis.X, TurningSlabSpec.Hinge.EDGE_MIN, false);
TurningSlabEntity slab = TurningSlabs.hold(level, hatch, 90.0F, 20);
slab.turnTo(0.0F, 20, Ease.SMOOTH);
```

- **`turn`:** ends on a half or full turn. Stairs, slabs and facing blocks are flipped to match.
- **`hold`:** stops at any other angle and stays solid there until you call `turnTo`.
- **Riders:** with `carryRiders` on, anything standing on either face of a centre-hinged slab rides a half turn and lands on the other
  face with its gravity flipped. Players can walk, sprint and jump on it while it turns, but stop at its edge until it lands. Mobs and
  items are held where they stood. Bystanders are pushed aside.
- **Inverted effect:** landing on the underside gives a living rider Inverted with no time limit, and landing on top clears it. Curing it
  on the underside drops them. Items, riders that can't have the effect, and entities with forced gravity are flipped directly instead.
- **`forceComplete`:** finishes at once. Removing the slab entity does the same, so blocks aren't lost.
- **Limits:** 8192 blocks, no block entities, and no two slabs in the same space. A bad request throws an
  `IllegalArgumentException` or `IllegalStateException`.
- **Events:** `onStarted`, `onHeld`, `onSettled` and `onRidersReleased` run on the server. `addPushExclusion` keeps an entity from being
  carried or pushed.

Ops can try it with `/anthology slab grid <pos>`, then `turn`, `hold`, `back`, `wave` and `reset`.

## See-through portals

Package `com.craisinlord.anthology.portal`. Extend `PortalEntity` and register the entity type yourself. The
saved data and the type ID stay yours.

```java
public class WarpPortal extends PortalEntity {
    public void place(Direction facing, BlockPos anchor) {
        this.anchor = anchor;
        this.setGeometry(facing, Direction.UP, 1, 2);
    }

    public PortalAppearance appearance() { return APPEARANCE; }
    protected boolean isStillValid(ServerLevel level) { return !level.getBlockState(this.anchor).isAir(); }
}

portalA.linkTo(portalB);
portalB.linkTo(portalA);
```

`linkTo` is one-way, so link both portals.

`setGeometry(facing, upAxis, width, height)` sets which way the portal faces and its size in blocks.

- **Required:** `appearance()` gives the colour, rim texture and surface texture (fancy and fast). `isStillValid`
  is checked each tick, and the portal closes when it returns false.
- **Optional overrides:**
  - `sounds()` (a `PortalSounds` record of enter, exit and ambient sounds).
  - `ambientPitch()`.
  - `canTransit(Entity)`.
  - `min/maxExitSpeed()`.
  - `tickBeforeTransit` (return `true` to skip transit this tick).
  - `clientTick()`.
  - `hasCustomView()`.
  - `saveExtra`/`loadExtra` for your own NBT.
- **Transit:** entities keep their momentum and exit facing the right way. Riders and passengers go through
  together, and so do projectiles and items. Sideways and upside-down portals work, as do inverted entities.
  Players cross with client-side prediction, so there is no rubber-banding. All of it stays within one dimension.
- **Rendering:** register `PortalEntityRenderer<YourPortal>` for your type. Live views use a stencil, with a
  framebuffer fallback. They can nest (portals seen through portals) and work with Sodium and Iris.

### Hooks

| Hook | Use |
| --- | --- |
| `PortalHooks.setSettings(PortalSettings)` | Global settings: see-through on/off, max live views, exit speeds and fancy surfaces. Hook these to your config. |
| `PortalHooks.addTransitExclusion(Predicate<Entity>)` | Entities that never cross, such as the projectile that creates portals. |
| `PortalHooks.addTransitListener(TransitListener)` | Called after any entity crosses. |
| `PortalClientHooks.registerCustomView(Predicate<PortalEntity>, CustomView)` | Draws something other than the linked portal's view. Antarchy uses this for portals to the moon. |
| `PortalClientHooks.setOutlinePolicy(OutlinePolicy)` | Decides which portals a player sees outlined through walls. |

## Camera shake

```java
CameraShakeSync.sendNearby(serverLevel, impactPos, 0.8F, 20, 24.0F);

CameraShake.register(this, 32.0D, 0.6F, () -> this.isStomping());
CameraShake.addStrengthSource(cameraPos -> myBossNearbyStrength(cameraPos));
```

- **Server-triggered impacts** fade with distance and time.
- **Client-side sources** (`register` and `addStrengthSource`) shake continuously while active.
- **Combined result:** shakes stack into a single yaw, pitch and roll offset.

## Cross-dimension travel

```java
CrossDimensionTravelApi.transferToSafePosition(entity, destinationLevel, preferredPos);
Vec3 spot = CrossDimensionTravelApi.findSafePosition(entity, destinationLevel, preferredPos);
```

It searches up to 8 blocks around the preferred position for a safe spot with room to stand and no fluid, using
only chunks that are already loaded. It then moves the entity there and sets its portal cooldown. Make sure the
target area is loaded first, for example with a chunk ticket. If no spot is found, it returns `false` (or `null`)
and the entity stays put. The entity arrives with no momentum.

## Networking helper

`AnthologyNetwork.registerClientbound`/`registerServerbound` registers a payload once from common code, and
Anthology wires it up on each loader. You may use it for your own payloads. Server-bound handlers run on the
server thread.

## Old Antarchy IDs

Worlds made with Antarchy before 2.2.2 keep working. `antarchy:inverted`, `antarchy:dilated`,
`antarchy:contracted` and `antarchy:time_dilation_field` Anthology reads too.

## License

All Rights Reserved.
