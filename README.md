# Better Trees

A Minecraft Fabric mod. Canopies that taper instead of ending in a flat cube, and saplings that behave like seeds.


## What This Mod Does

A vanilla tree stops dead at the edge of its outermost leaf block, which from any distance reads as a green box with a trunk under it. This replaces those edge leaves with **stair-shaped leaves**, so a canopy rounds off the way a real one does. It is a small change made in a lot of places at once, and the result is a skyline rather than a stack of cubes.

Three smaller things ride along: some trees grow far larger than they should, a tree chopped at the trunk comes down whole, and a sapling nobody picks up eventually plants itself.

## Leaf Stairs

After any tree finishes generating — from a sapling, from worldgen, or drawn as part of a structure — its outermost edge leaves are swapped for matching leaf stairs. Trees a structure places get the same treatment as ones that grow, so a village orchard does not stand out against the forest behind it.

Every leaf in the game has stairs, azalea and flowering azalea included. So do the caps of the huge mushrooms and the huge fungi: the rim of a red mushroom, the plate of a brown one, and the wart of a crimson or warped fungus step down at their edges the same way. The slots vanilla leaves where a cap's skirt turns a corner, through which you could see the stem of a red one, are filled in first.

**They are leaves, not decoration.** They decay when disconnected from logs, on the scheduled tick rather than a minute later, and so do vanilla leaves here: a felled crown comes down one ring per tick from where the log was, core and shell together. They block snow according to their orientation, they cannot be waterlogged, and they are walked on like stairs rather than like a full block.

**They are tinted to match their parent.** Biome-dependent foliage colour for most species, fixed tints for spruce and birch, untinted for cherry, pale oak and azalea. Poplars get stairs too, in all three of their colours.

## Leaves Keep To Their Own Wood

Vanilla asks only whether there is *a* log within six blocks. So a birch beam run through a wall holds a felled oak's crown up in the air, and clearing a tree farm leaves a shell of somebody else's leaves standing in it.

Here a leaf only counts wood of its own species. Fell an oak and its leaves come down, whatever else is nearby; build with any log you like and nothing sticks to it. Leaves do not prop each other up across species either, so an oak canopy touching a birch one keeps its own edges.

**Worked out from names, not from a table.** A mod shipping `walnut_log` and `walnut_leaves` is handled the day it is installed, with no datapack and no entry to add. The few that do not follow the rule - azalea, which grows on oak, and bamboo - are named individually.

**Unknown means yes.** A block whose name says nothing gets vanilla's own answer. Support is only ever taken away when the neighbour is certainly a different tree, because being wrong in that direction deletes somebody's canopy and being wrong in the other leaves it exactly as it was.

This mod's leaf stairs are covered for free: they are leaves, and their names carry their species the same way vanilla's do.

## Ancient Trees

A small chance — 0.5%, during worldgen only — that a tree generates as its larger fancy or mega variant instead of the normal form, for the species that have one. Big enough to be worth walking to, rare enough that finding one is an event.

**Worldgen only, deliberately.** Saplings used to roll for it too, at about 1%, which quietly made an ancient a crop: plant enough and you get one, and the rarity that made it worth walking to was gone. They are something you come across now, not something you farm. The roll is gated on the tree being placed into a chunk that is still generating rather than into a world that already exists, because a sapling growing runs the very same feature — deleting the sapling path alone would have left the worldgen roll firing for saplings anyway.

An ancient conifer's cone has to clear its own trunk, so the shape holds up rather than growing through itself.

**Every vanilla tree can be ancient**, each in its own shape: oak's spreading heads, acacia's umbrellas, cherry's cloud, birch's slim column, jungle's emergent crowns, mangrove's paired crowns, and poplar as the Lombardy column it is in life, several times taller than it is wide. Spruce rolls evens between vanilla's two big forms: the mega spruce, bushy to the ground, and the mega pine, a bare trunk with its crown at the top. Where vanilla has a bigger form the ancient grows from it; where it has none, from the tree already standing, which is also how a yellow poplar or an azalea keeps its own leaves.

An ancient wears one crown, at the top. The crown of the tree it grew from comes off first, rather than being left round the foot of a much taller trunk, except on a spruce or a poplar, whose new foliage carries on down from the old as one cone or one column. Only that tree's own leaves come off: a leaf a neighbour's log holds up stays put.

Huge mushrooms and huge fungi go ancient at the same odds: a red mushroom as a domed cap on a thick stem twice the height, a brown one as a plate the width of a house, a crimson or warped fungus as a stem a dozen blocks taller under a pagoda of wart lit through with shroomlight.

## Whole Trees Fall

Cut through a tree's trunk with an axe and the whole tree comes down: it drops onto the stump, tips over away from you, straight along the ground's grid, and lies where it fell. Its trunk lands flat beside the stump, logs lying on their side ready to chop up. Its crown lands with it: every leaf that comes down level with the trunk or above it and lands against wood stays a leaf, and stays put until you chop that wood away. The leaves driven down into the ground below the trunk break as decay would have broken them, saplings, sticks and apples included, and so do those that land with no log against them, or where the ground or something on it is already in that spot. Its branches break off as loose logs. It costs the axe one point, the swing that cut it, however big the tree.

**Thick trunks need cutting through.** A dark oak, a pale oak, or a giant spruce or jungle tree stands on four logs, and it stands until you have cut all four at that height; each of the first three comes away as one log, as any log does. The last one brings it down.

**It lies on the ground, not on a bump.** Each log of a fallen trunk settles down onto whatever is under it, so a trunk over a dip sinks into it instead of bridging it. Where something stands in the trunk's way, a stone, a fence, the rise of a hill, the trunk snaps there: that log drops as a loose log, the thing in the way is left as it was, and the pieces either side lie down on their own.

Cut it higher up and only what is above the cut falls; the rest stays as a stump.

**Sneak to take one log.** Or turn it off for yourself on Better Trees' page of the mod menu (`/pandorical settings better-trees-justfatlard felling false` without Pandorical). Operators can turn it off for everyone, and set the largest tree that falls whole, 256 logs unless they say otherwise; a bigger one is chopped a log at a time, and says so.

**A fallen trunk is just wood.** Chop it a log at a time, or a crack at a time with Powerstrike's enchantment. So is a branch: cutting a log that lies on its side never brings anything down.

**Only trees.** It has to look like nothing else before it falls, because a felled log cabin cannot be put back:

- a crown of natural leaves, which nobody can place, so a pillar of logs is chopped like any log, and so is a tree somebody has hedged with leaves of their own;
- nothing built against its logs: a plank, a fence, a torch, a sign or a stone, a treehouse floor or a cabin wall leaves the tree to be chopped by hand. So does a bee nest, or a creaking heart, which would be left hanging in the air;
- only the logs of its own species, joined to the one you cut and no lower than it, and only the leaves that nothing else holds up. A neighbouring tree's crown, of the same kind and touching, keeps every leaf its own wood holds, by the same rule leaves decay by here.

**Never into anybody's glue.** A tree any of whose blocks, or any place it would land, is glued against you with [Kragle](https://github.com/fatlard1993/kragle), or held by anything else that answers Pandorical's work rights, does not fall; you are told why. Nor does one reaching into land that is not loaded.

The fall is drawn by Pandorical on the clients that can draw it. Where nobody near can, the tree comes down at once, lying where it would have landed. Logs and leaves only lie down in open places, air or grass, flowers and snow they knock aside, never water; one that meets anything else drops there instead.

## Self-Seeding Saplings

Saplings fall out of trees by the thousand and are picked up by nobody. Left alone they sit as items until they despawn, which is the one thing a seed does not do.

A dropped sapling lying on ground it could grow in gets **one chance** to take root there, at about 60%, rolled once — not once per tick, because a repeated roll of any size is a certainty given long enough. The ones that fail despawn the way they always did, so a forest floor does not carpet over.

It waits a minute first. Five seconds was the original number and it was not long enough to be either thing: saplings rooted under players walking over to collect them, and a stack set down for a moment was gone. A minute is well short of vanilla's five-minute despawn, so a seed that takes has genuinely been left.

It is not only saplings: any dropped item that places a plant gets the same one chance, and the plant itself decides whether it could live where it lies.

## Pandorical

Better Trees registers its leaf stairs through Pandorical — each one standing in for its vanilla leaf block — and applies the per-species tint through it as well, and draws a felled tree falling with its display spins. It also asks Pandorical clients to cull the inside of leaf canopies, since nobody stands in a crown to see those faces. Pandorical is required on **both** server and client; there is no vanilla-client fallback, because a client with no leaf stairs has nothing to draw.

With [block-tip](https://github.com/fatlard1993/block-tip) installed, a leaf stair names itself as the leaf it is, and a cap stair as the cap.

## Works with other mods

Leaves Be Gone hurries leaf decay too, which Better Trees already does for felled crowns; its manifest lists it as a conflict, so the loader says so at startup.

## Development

Installing, building and the map of the source are in [DEVELOPMENT.md](DEVELOPMENT.md).

## License

MIT, see [LICENSE](LICENSE).
