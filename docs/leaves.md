# Leaves

## Leaf stairs

After any tree finishes generating, from a sapling, from worldgen or drawn as part of a structure, its outermost edge leaves are swapped for matching leaf stairs. Trees a structure places get the same treatment as ones that grow, so a village orchard does not stand out against the forest behind it.

Every leaf in the game has stairs, azalea and flowering azalea included. So do the caps of the huge mushrooms and the huge fungi: the rim of a red mushroom, the plate of a brown one, and the wart of a crimson or warped fungus step down at their edges the same way. The slots vanilla leaves where a cap's skirt turns a corner, through which you could see the stem of a red one, are filled in first.

**They are leaves, not decoration.** They decay when disconnected from logs, on the scheduled tick rather than a minute later, and so do vanilla leaves here: a felled crown comes down one ring per tick from where the log was, core and shell together. They block snow according to their orientation, they cannot be waterlogged, and they are walked on like stairs rather than like a full block.

**They are tinted to match their parent.** Biome-dependent foliage colour for most species, fixed tints for spruce and birch, untinted for cherry, pale oak and azalea. Poplars get stairs too, in all three of their colours.

## Leaves keep to their own wood

Vanilla asks only whether there is *a* log within six blocks. So a birch beam run through a wall holds a felled oak's crown up in the air, and clearing a tree farm leaves a shell of somebody else's leaves standing in it.

Here a leaf only counts wood of its own species. Fell an oak and its leaves come down, whatever else is nearby; build with any log you like and nothing sticks to it. Leaves do not prop each other up across species either, so an oak canopy touching a birch one keeps its own edges.

## Works with other mods

With [block-tip](https://github.com/fatlard1993/block-tip) installed, a leaf stair names itself as the leaf it is, and a cap stair as the cap.
