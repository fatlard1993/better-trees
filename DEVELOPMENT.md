# Better Trees - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Source Map

| File | What is in it |
|---|---|
| `LeafStairsBlock.java` | The block: decay, snow, waterlogging, and being stood on |
| `LeafStairsProcessor.java` | Finding a finished tree's edge leaves and swapping them |
| `AncientTrees.java` | The roll for an oversized variant, and keeping its shape honest |
| `TieredSpruce.java` | The ancient spruce in tiers, built whole rather than grown from a vanilla form |
| `AncientMushrooms.java` | Cap stairs and the ancient form for huge mushrooms and fungi |
| `LeafKinship.java` | Which wood a leaf belongs to, worked out from names |
| `SelfSeeding.java` | A dropped sapling's one chance to take root |
| `felling/Tree.java` | Which blocks a cut log's tree is, and when it is not a tree at all |
| `felling/Felling.java` | The settings, the checks, and the fall: a drop onto the stump and a quarter turn, drawn as block displays gliding and spinning. `uncut` keeps a thick trunk standing until the last log of the cut's layer goes, `trunk` picks the logs that land lying down, `Landing` settles each onto the ground or snaps it where the row is taken, and what comes down more than `BUSTS` below the tree's foot drops in one heap; fall-side leaves and branches land as their drops, the rest of the crown as leaves where it lands against wood, and as its drops where it does not |
| `api/TreeFelling.java` | For other mods: `fells(player, state)`, whether this player's swing at this log is one Felling takes (a log, an axe, not sneaking, both settings on). It answers the rules, not the shape: a log that is no tree still answers yes, and then comes down alone. Powerstrike asks it so no tree is cut twice |
| `mixin/TreeFeatureMixin.java` | Trees placed by worldgen |
| `mixin/StructureTemplateMixin.java` | Trees a structure draws |
| `mixin/LeafDecayMixin.java` | Decaying on the scheduled tick |
| `mixin/SeparatedLeavesMixin.java` | Leaves counting only their own wood |
| `mixin/Huge*FeatureMixin.java` | Huge mushrooms and fungi, once grown |
| `mixin/ItemEntityMixin.java` | The dropped sapling's timer |
| `integration/LeafTipRegistration.java` | block-tip naming |

## Leaves And Their Own Wood

**Worked out from names, not from a table.** A mod shipping `walnut_log` and `walnut_leaves` is handled the day it is installed, with no datapack and no entry to add. The few that do not follow the rule - azalea, which grows on oak, and bamboo - are named individually.

**Unknown means yes.** A block whose name says nothing gets vanilla's own answer. Support is only ever taken away when the neighbour is certainly a different tree, because being wrong in that direction deletes somebody's canopy and being wrong in the other leaves it exactly as it was.

This mod's leaf stairs are covered for free: they are leaves, and their names carry their species the same way vanilla's do.

## Ancient Trees From Worldgen Only

Saplings used to roll for an ancient too, at about 1%, which quietly made an ancient a crop: plant enough and you get one, and the rarity that made it worth walking to was gone. The roll is gated on the tree being placed into a chunk that is still generating rather than into a world that already exists, because a sapling growing runs the very same feature — deleting the sapling path alone would have left the worldgen roll firing for saplings anyway.

## Building

Better Trees builds against Pandorical's live source, not a published artifact: `settings.gradle` includes `../pandorical`. It also compiles against block-tip's jar for the optional tip integration, so build that first.

```bash
./gradlew build
```

The built jar will be in `build/libs/`.

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).
