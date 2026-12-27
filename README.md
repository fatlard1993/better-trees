# Better Trees

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/better-trees"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Canopies that taper instead of ending in a flat cube, and saplings that behave like seeds.

![Oak and spruce forest seen from above, each canopy stepping down at its edges instead of ending in a flat green box](screenshots/forest.jpg)

A vanilla tree stops dead at the edge of its outermost leaf block, which from any distance reads as a green box with a trunk under it. This replaces those edge leaves with **stair-shaped leaves**, so a canopy rounds off the way a real one does. It is a small change made in a lot of places at once, and the result is a skyline rather than a stack of cubes.

Three smaller things ride along: some trees grow far larger than they should, a tree chopped at the trunk comes down whole, and a sapling nobody picks up eventually plants itself.

## What it does

- **Leaf stairs.** After any tree finishes generating, its outermost edge leaves are swapped for matching leaf stairs. They are leaves, not decoration: they decay, they are tinted to match their parent, and they are walked on like stairs.
- **Leaves keep to their own wood.** A leaf only counts wood of its own species, so fell an oak and its leaves come down, whatever else is nearby.
- **Ancient trees.** A small chance, 0.5% and during worldgen only, that a tree generates as its larger fancy or mega variant.
- **Whole trees fall.** Cut through a tree's trunk with an axe and the whole tree comes down creaking, away from you or toward its heavier side. **Stand clear:** it hurts whoever it lands on. A big one smashes smaller trees in its way, and every fall sounds like its size and what it lands on. **Sneak to take one log.**
- **Self-seeding saplings.** A dropped sapling lying on ground it could grow in gets one chance to take root there.

## Learn more

- [Leaves](docs/leaves.md): leaf stairs and cap stairs, how they decay and are tinted, leaves that keep to their own wood, and what [block-tip](https://github.com/fatlard1993/block-tip) calls them.
- [Ancient trees](docs/ancient-trees.md): how rare they are, why a sapling never grows one, and each species' ancient shape, huge mushrooms and fungi included.
- [Whole trees fall](docs/felling.md): how a tree falls and lands, thick trunks, turning it off, and what it will not fell.
- [Self-seeding saplings](docs/saplings.md): the one chance a dropped sapling gets, and why it waits a minute.

## For server owners

### Pandorical

Better Trees registers its leaf stairs through Pandorical, each one standing in for its vanilla leaf block, and applies the per-species tint through it as well, and draws a felled tree falling with its display spins. It also asks Pandorical clients to cull the inside of leaf canopies, since nobody stands in a crown to see those faces. [Pandorical](https://github.com/fatlard1993/pandorical) is required on **both** server and client; there is no vanilla-client fallback, because a client with no leaf stairs has nothing to draw. The server needs [Fabric API](https://modrinth.com/mod/fabric-api) as well.

### Compatibility

FallingTree fells trees too, and Leaves Be Gone and the Fast Leaf Decay mods hurry leaf decay, which Better Trees already does for felled crowns. Each is listed as a conflict in this mod's manifest, so the loader says so at startup.

### Development

Installing, building and the map of the source are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
