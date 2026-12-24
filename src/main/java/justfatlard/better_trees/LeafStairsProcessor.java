package justfatlard.better_trees;

import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class LeafStairsProcessor {

    private record Conversion(BlockPos pos, BlockState state) {}

    private static final Direction[] HORIZONTALS = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    // ── Entry point ──────────────────────────────────────────────────────────

    /**
     * @param ancient True when this was an ancient growth (fancy sapling or worldgen swap).
     *                Uses a much larger scan box and enables the outward halo.
     */
    public static void process(LevelAccessor level, BlockPos origin,
                               RandomSource random, boolean ancient) {
        // Ancient amplified trees can reach 60+ blocks tall and spread 12+ horizontally.
        int hRad = ancient ? 16 : 8;
        int maxY  = ancient ? 65 : 16;

        processBox(level, origin.offset(-hRad, 0, -hRad), origin.offset(hRad, maxY, hRad), ancient);
    }

    /**
     * Converts every leaf edge inside an explicit box.
     *
     * <p>Trees drawn into a structure template arrive here rather than through {@link #process}:
     * they are template blocks, never grown by a feature, so there is no trunk origin to measure a
     * scan radius from - only the box the placement wrote into.
     */
    public static void processBox(LevelAccessor level, BlockPos min, BlockPos max, boolean ancient) {
        List<Conversion> conversions = buildEdgeStairs(level, min, max);

        // Inner top-layer pass: flood-fill inward from the outer edge stairs, one ring
        // per iteration, until no top-layer leaves remain; see buildInnerTopLayer.
        {
            Set<BlockPos> occupied = new HashSet<>();
            for (Conversion c : conversions) occupied.add(c.pos());
            List<Conversion> frontier = conversions;
            List<Conversion> layer;
            while (!(layer = buildInnerTopLayer(level, frontier, occupied)).isEmpty()) {
                conversions.addAll(layer);
                frontier = layer;
            }
        }

        if (ancient) {
            conversions.addAll(buildAncientHalo(level, conversions));
        }

        for (Conversion c : conversions) {
            setGuarded(level, c.pos(), c.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    // ── Edge stair conversion ────────────────────────────────────────────────

    private static List<Conversion> buildEdgeStairs(LevelAccessor level,
                                                     BlockPos min, BlockPos max) {
        List<Conversion> conversions = new ArrayList<>();

        for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
            BlockState state = stateAt(level, cursor);

            Block stairsBlock = stairsFor(state);
            if (stairsBlock == null) continue;

            int openCount = 0;
            Direction primaryDir = null;
            for (Direction dir : HORIZONTALS) {
                if (isOpen(level, cursor.relative(dir))) {
                    openCount++;
                    if (primaryDir == null) primaryDir = dir;
                }
            }

            if (openCount == 0) continue;
            if (openCount > 2) {
                // Top-layer protrusions (arm-ends of thin discs) have 3-4 open horizontal
                // sides and are skipped by the normal path, leaving the entire top disc
                // unconverted.  Salvage them: if air above and solid below, emit a STRAIGHT
                // BOTTOM-half stair facing toward the one solid neighbor (i.e. inward) so
                // buildInnerTopLayer can flood-fill the rest of the top cap from them.
                if (isOpen(level, cursor.above()) && !isOpen(level, cursor.below())) {
                    Direction capFacing = Direction.NORTH; // fallback for fully isolated leaf
                    for (Direction dir : HORIZONTALS) {
                        if (!isOpen(level, cursor.relative(dir))) { capFacing = dir; break; }
                    }
                    BlockState newState = stairState(stairsBlock, state, capFacing, Half.BOTTOM, StairsShape.STRAIGHT);
                    conversions.add(new Conversion(cursor.immutable(), newState));
                }
                continue;
            }
            if (openCount == 2 && isOpen(level, cursor.relative(primaryDir.getOpposite()))) continue;

            Direction facing   = primaryDir.getOpposite();
            Direction leftDir  = primaryDir.getCounterClockWise();
            Direction rightDir = primaryDir.getClockWise();
            boolean   leftOpen  = isOpen(level, cursor.relative(leftDir));
            boolean   rightOpen = isOpen(level, cursor.relative(rightDir));
            if (leftOpen && rightOpen) continue;

            StairsShape shape = leftOpen  ? StairsShape.OUTER_LEFT
                              : rightOpen ? StairsShape.OUTER_RIGHT
                              :             StairsShape.STRAIGHT;

            boolean openAbove = isOpen(level, cursor.above());
            boolean openBelow = isOpen(level, cursor.below());
            Half half = (!openAbove && openBelow) ? Half.TOP : Half.BOTTOM;

            BlockState newState = stairState(stairsBlock, state, facing, half, shape);

            conversions.add(new Conversion(cursor.immutable(), newState));
        }

        return conversions;
    }

    /**
     * The stairs this block's edge becomes, or null: a leaf that is not persistent and not a
     * stair already, or a huge mushroom's or fungus's cap. Anything else keeps its corners.
     */
    private static Block stairsFor(BlockState state) {
        if (state.is(BlockTags.LEAVES)) {
            if (state.getValue(LeavesBlock.PERSISTENT)) return null;
            if (state.getBlock() instanceof LeafStairsBlock) return null;
            return Main.LEAF_STAIRS_MAP.get(state.getBlock());
        }
        return Main.CAP_STAIRS_MAP.get(state.getBlock());
    }

    /** A cap, a cap's stairs, or a mushroom stem: the parts of a huge mushroom that are not leaves or logs. */
    private static boolean isCapOrStem(BlockState state) {
        Block block = state.getBlock();
        return Main.CAP_STAIRS_MAP.containsKey(block) || Main.CAP_STAIRS_MAP.containsValue(block)
            || block == Blocks.MUSHROOM_STEM;
    }

    /** The stair state in place of {@code from}: a leaf stair keeps the leaf's distance, a cap stair has none. */
    private static BlockState stairState(Block stairs, BlockState from, Direction facing, Half half, StairsShape shape) {
        BlockState state = stairs.defaultBlockState()
            .setValue(LeafStairsBlock.HORIZONTAL_FACING, facing)
            .setValue(LeafStairsBlock.HALF,              half)
            .setValue(LeafStairsBlock.STAIRS_SHAPE,      shape);
        if (from.hasProperty(LeavesBlock.DISTANCE) && state.hasProperty(LeavesBlock.DISTANCE)) {
            state = state.setValue(LeavesBlock.DISTANCE, from.getValue(LeavesBlock.DISTANCE));
        }
        return state;
    }

    // ── Inner top-layer conversion ───────────────────────────────────────────

    /**
     * One flood-fill step of the inner top-layer pass.  For each STRAIGHT stair in
     * {@code frontier}, looks one step inward (in the stair's facing direction) and
     * converts that leaf if it is on the canopy's top layer (air above, solid below)
     * and not already claimed in {@code occupied}.
     *
     * <p>Called iteratively from {@link #process}: each call adds one more ring of
     * half=TOP stairs until no more top-layer leaves remain reachable, ensuring the
     * entire flat cap is converted regardless of crown width.
     *
     * @param occupied shared set of already-claimed positions; updated in place
     */
    private static List<Conversion> buildInnerTopLayer(LevelAccessor level,
                                                        List<Conversion> frontier,
                                                        Set<BlockPos> occupied) {
        List<Conversion> result = new ArrayList<>();

        for (Conversion c : frontier) {
            BlockState cs = c.state();
            // Propagate inward from STRAIGHT stairs (either half).
            if (cs.getValue(LeafStairsBlock.STAIRS_SHAPE) != StairsShape.STRAIGHT) continue;

            Direction facing   = cs.getValue(LeafStairsBlock.HORIZONTAL_FACING);
            BlockPos  innerPos = c.pos().relative(facing); // one step toward the interior

            if (!occupied.add(innerPos)) continue; // already claimed

            BlockState inner = stateAt(level, innerPos);
            if (stairsFor(inner) == null) continue;

            // Must be on the canopy top: air above, solid below.
            if (!isOpen(level, innerPos.above())) continue;
            if ( isOpen(level, innerPos.below())) continue;

            Block stairsBlock = stairsFor(inner);

            // Same facing as the outer stair, but half=TOP: solid top surface
            // (smooth from above), bevel at the bottom-exterior edge (visible
            // from the side, continuing the stepped canopy-top profile).
            BlockState newState = stairState(stairsBlock, inner, facing, Half.TOP, StairsShape.STRAIGHT);

            result.add(new Conversion(innerPos.immutable(), newState));
        }

        return result;
    }

    // ── Worldgen fancy-feature swap ──────────────────────────────────────────

    /**
     * Replaces the just-placed worldgen tree with its fancy/mega species variant,
     * then amplifies the result into a truly massive ancient form.
     * Returns true on success (caller applies large scan + halo), false if no fancy
     * variant exists for this species or the feature failed (original tree restored).
     */
    public static boolean placeAncientExtension(LevelAccessor levelAccessor,
                                                ChunkGenerator chunkGenerator,
                                                BlockPos origin,
                                                RandomSource random) {
        if (!(levelAccessor instanceof WorldGenLevel level)) return false;

        BlockPos min = origin.offset(-8, 0, -8);
        BlockPos max = origin.offset( 8, 16, 8);

        // Determine species from dominant log type - and the leaf, which does not always follow it.
        Map<Block, Integer> logCounts = new HashMap<>();
        Map<Block, Integer> leafCounts = new HashMap<>();
        for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
            BlockState s = stateAt(level, cursor);
            if (s.is(BlockTags.LOGS)) {
                logCounts.merge(s.getBlock(), 1, Integer::sum);
            } else if (s.is(BlockTags.LEAVES) && !s.getValue(LeavesBlock.PERSISTENT)) {
                leafCounts.merge(s.getBlock(), 1, Integer::sum);
            }
        }
        Block dominantLog = dominant(logCounts);
        if (dominantLog == null) return false;

        ResourceKey<Feature> fancyKey = AncientTrees.LOG_TO_FANCY.get(dominantLog);

        // Azalea is poplar's problem wearing different leaves, and it had gone unnoticed because
        // its log does not give it away: an azalea tree is built from OAK logs, so it matched the
        // oak entry above and was rebuilt as a fancy oak - azalea leaves swapped for plain ones,
        // every time one went ancient.
        //
        // That is worse than a colour change. Azalea leaves are the game's one surface sign of a
        // lush cave underneath, so repainting them does not just lose a look, it erases the only
        // clue that anything is down there. Sent to the in-place path instead, which reads the leaf
        // off the tree standing in front of it and therefore keeps whatever it finds.
        if (isAzalea(dominant(leafCounts))) fancyKey = null;
        AncientTrees.SpruceForm spruce = dominantLog == Blocks.SPRUCE_LOG ? AncientTrees.SpruceForm.roll(random) : null;
        boolean pine = spruce == AncientTrees.SpruceForm.PINE;
        if (pine) fancyKey = TreeFeatures.MEGA_PINE;

        // No bigger variant to swap in, so grow the ancient form out of the tree already standing.
        //
        // Poplar is why this exists. It has three leaf colours behind one log, so there is no single
        // feature that can be substituted without repainting two thirds of the poplars that go
        // ancient. Amplifying in place reads the dominant leaf from the tree itself, so a yellow
        // poplar stays yellow. Bailing out here, which is what used to happen, meant poplar could
        // never be ancient at all.
        if (fancyKey == null) {
            amplifyAncientTree(level, origin, random, false);
            return true;
        }

        Optional<Holder.Reference<Feature>> feature = level.registryAccess()
            .lookupOrThrow(Registries.FEATURE)
            .get(fancyKey);
        if (feature.isEmpty()) return false;

        // Save existing tree for restoration on failure. This tree only: a forest stands close, and
        // the box this used to clear took a bite out of every neighbour that reached into it.
        Map<BlockPos, BlockState> saved = new HashMap<>();
        OwnTree own = ownTree(level, origin, min, max);
        for (BlockPos pos : own.logs()) saved.put(pos, stateAt(level, pos));
        for (BlockPos pos : own.leaves()) saved.put(pos, stateAt(level, pos));
        for (BlockPos pos : saved.keySet()) setGuarded(level, pos, Blocks.AIR.defaultBlockState(), 4);
        dropUnsupported(level, saved.keySet());

        if (spruce == AncientTrees.SpruceForm.TIERED) {
            TieredSpruce.grow(level, origin, random);
            return true;
        }

        if (!feature.get().value().place(level, chunkGenerator, random, origin)) {
            for (Map.Entry<BlockPos, BlockState> e : saved.entrySet()) setGuarded(level, e.getKey(), e.getValue(), 4);
            return false;
        }

        // Fancy feature placed; now amplify it into a massive ancient form.
        amplifyAncientTree(level, origin, random, pine);
        return true;
    }

    // ── Ancient amplification ────────────────────────────────────────────────

    /**
     * Amplifies the fancy feature just placed at {@code origin} into a massive
     * ancient form: thickens the trunk, extends it, then builds species-appropriate
     * crown heads from horizontal disc layers (not spheroids: disc layers give the
     * characteristic Minecraft stepped silhouette and jagged edge).
     *
     * <p>Called for both sapling-grown ancient trees (from {@link TreeFeatureMixin}
     * before edge-stair processing) and worldgen ancient trees (from
     * {@link #placeAncientExtension} after the fancy feature is placed).
     */
    /** Azalea leaves, in either of their two forms; the flowering one is the same tree in bloom. */
    private static boolean isAzalea(Block leaf) {
        return leaf == Blocks.AZALEA_LEAVES || leaf == Blocks.FLOWERING_AZALEA_LEAVES;
    }

    private static void amplifyAncientTree(WorldGenLevel level, BlockPos origin,
                                          RandomSource random, boolean pine) {
        BlockPos surveyMin = origin.offset(-12, 0, -12);
        BlockPos surveyMax = origin.offset( 12, 36, 12);

        Map<Block, Integer> logCounts  = new HashMap<>();
        Map<Block, Integer> leafCounts = new HashMap<>();
        int topmostLogY = origin.getY();

        for (BlockPos cursor : BlockPos.betweenClosed(surveyMin, surveyMax)) {
            BlockState s = stateAt(level, cursor);
            if (s.is(BlockTags.LOGS)) {
                logCounts.merge(s.getBlock(), 1, Integer::sum);
                topmostLogY = Math.max(topmostLogY, cursor.getY());
            } else if (s.is(BlockTags.LEAVES) && !s.getValue(LeavesBlock.PERSISTENT)) {
                leafCounts.merge(s.getBlock(), 1, Integer::sum);
            }
        }

        if (logCounts.isEmpty() || leafCounts.isEmpty()) return;

        Block logType  = dominant(logCounts);
        Block leafType = dominant(leafCounts);
        int   fancyH   = topmostLogY - origin.getY();

        boolean isBirch    = logType == Blocks.BIRCH_LOG;
        boolean isConifer  = logType == Blocks.SPRUCE_LOG;
        boolean isJungle   = logType == Blocks.JUNGLE_LOG;
        boolean isAcacia   = logType == Blocks.ACACIA_LOG;
        boolean isDarkOak  = logType == Blocks.DARK_OAK_LOG;
        boolean isCherry   = logType == Blocks.CHERRY_LOG;
        boolean isPaleOak  = logType == Blocks.PALE_OAK_LOG;
        boolean isMangrove = logType == Blocks.MANGROVE_LOG;
        boolean isPoplar   = logType == Blocks.POPLAR_LOG;
        // A pine is a conifer whose crown sits at the top of a bare trunk; the cone is the spruce's.
        boolean isPine     = isConifer && pine;
        // Oak and azalea (oak logs) fall through to the oak branch.

        BlockState logState = logType.defaultBlockState();

        // ── The crown it had comes off first ────────────────────────────────
        // The new crown goes at the top of a trunk eight to twenty blocks taller, so the one the
        // tree grew with would be left hanging round the trunk's foot, a ring of leaves at the
        // bottom of a tree that has its crown somewhere else. Its leaf has been read above, so the
        // ancient still wears it. Spruce and poplar keep theirs: each builds its new foliage on
        // from the old, a cone or a column, and taking the old off would leave a bare stretch.
        if (!isPoplar && !(isConifer && !isPine)) {
            Set<BlockPos> crown = ownTree(level, origin, surveyMin, surveyMax).leaves();
            for (BlockPos pos : crown) setGuarded(level, pos, Blocks.AIR.defaultBlockState(), 4);
            dropUnsupported(level, crown);
        }

        // ── Trunk thickening ────────────────────────────────────────────────
        // Lower 2/3 of original tree height → radius-2 circle (~5 wide).
        // Upper portion → radius 1 taper.  Birch and cherry stay radius 1.
        boolean slimTrunk = isBirch || isCherry;
        int thickenTo = origin.getY() + (fancyH * 2 / 3) + 3;

        for (int y = origin.getY(); y <= topmostLogY + 3; y++) {
            int r = (!slimTrunk && y <= thickenTo) ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz <= r * r) {
                        BlockPos lp = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        BlockState there = stateAt(level, lp);
                        if (there.isAir() || (there.is(BlockTags.LEAVES) && !there.getValue(LeavesBlock.PERSISTENT)))
                            setGuarded(level, lp, logState, 4);
                    }
                }
            }
        }

        // ── Trunk extension ──────────────────────────────────────────────────
        int extension = isJungle  ? 20
                      : isPine    ? 10   // a pine's height is bare trunk; the clump is short
                      : isConifer ? 18
                      : isPoplar  ? 16   // a column, and a column is mostly height
                      : isBirch   ? 6    // SUPER_BIRCH is already very tall; short ext avoids bare trunk
                      : isAcacia  ? 8   // acacia is short and wide, not tall
                      : isDarkOak ? 14
                      : isCherry  ? 12
                      : isPaleOak ? 14
                      : isMangrove ? 10
                      :             14; // oak default

        int extRadius = (isConifer || isJungle || isDarkOak) ? 2 : 1;
        BlockPos extTop = new BlockPos(origin.getX(), topmostLogY, origin.getZ());

        for (int i = 1; i <= extension; i++) {
            for (int dx = -extRadius; dx <= extRadius; dx++) {
                for (int dz = -extRadius; dz <= extRadius; dz++) {
                    if (dx * dx + dz * dz <= extRadius * extRadius) {
                        BlockPos lp = extTop.above(i).offset(dx, 0, dz);
                        if (isOpen(level, lp)) setGuarded(level, lp, logState, 4);
                    }
                }
            }
        }
        extTop = extTop.above(extension);

        BlockState crownLeaf = leafType.defaultBlockState()
            .setValue(LeavesBlock.DISTANCE,    6)
            .setValue(LeavesBlock.PERSISTENT,  false)
            .setValue(LeavesBlock.WATERLOGGED, false);

        int v = random.nextInt(2); // 0 or 1: per-tree size variation

        // ── Species-appropriate crown placement ──────────────────────────────

        if (isPoplar) {
            // A Lombardy poplar is a column: a crown that hugs the trunk the whole way up and
            // narrows only at the very top, several times taller than it is wide. It wraps the
            // extension from its foot, so no bare trunk shows between the old crown and the new.
            int n = extension + 3;
            int[] column = new int[n];
            for (int i = 0; i < n; i++) {
                int fromTop = n - 1 - i;
                column[i] = i < 2 ? 2 : fromTop < 3 ? fromTop + 1 : 3 + v;
            }
            placeLoggedCluster(level, extTop.above(-(extension - 1)), column, crownLeaf, logState, random);

        } else if (isPine) {
            // A rounded clump on top of the bare trunk, wrapping its tip: the mega pine's own
            // shape, grown. The crown the pine had is gone by now, so the trunk below this is bare, as a pine's is.
            placeLoggedCluster(level, extTop.above(-3),
                         new int[]{ 3+v, 5+v, 6, 6, 5+v, 4, 2 }, crownLeaf, logState, random);

        } else if (isAcacia) {
            // Acacia is defined by its flat-topped umbrella silhouette, not a dome.
            // Profile builds wide and STAYS wide at the top (the "table" surface),
            // rather than narrowing off; bottom to top: narrow → wide → plateau.
            // Offset must clear the main crown's radius so the secondary umbrella is
            // visually distinct rather than subsumed.
            int offset = 9 + random.nextInt(3);  // 9-11: clears the radius-9 main crown
            Direction dir = HORIZONTALS[random.nextInt(4)];

            // Main: no gap above trunk (above(0)), flat plateau at top
            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 1, 3+v, 6+v, 8+v, 9+v, 9+v, 8+v }, crownLeaf, logState, random);
            // Secondary umbrella: lower and laterally displaced
            placeLoggedCluster(level, extTop.above(-3).relative(dir, offset),
                         new int[]{ 1, 2+v, 5+v, 7+v, 7+v, 6+v }, crownLeaf, logState, random);
            for (int i = 1; i <= offset; i++) {
                BlockPos b = extTop.above(-3).relative(dir, i);
                if (isOpen(level, b)) setGuarded(level, b, logState, 4);
            }

        } else if (isCherry) {
            // Multi-headed cloud canopy: start crown at trunk top (above(-1)) so
            // the trunk tip is nested inside the crown, not poking through it.
            // Two perpendicular secondary heads give the multi-direction blossom spread.
            int offset = 4 + random.nextInt(3);
            Direction dir1 = HORIZONTALS[random.nextInt(4)];
            Direction dir2 = dir1.getClockWise();

            placeLoggedCluster(level, extTop.above(-1),
                         new int[]{ 3+v, 5+v, 6+v, 6+v, 5+v, 3+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-1).relative(dir1, offset),
                         new int[]{ 2, 4+v, 5+v, 5+v, 3+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-2).relative(dir2, offset - 1),
                         new int[]{ 2, 3+v, 5+v, 4+v, 2 }, crownLeaf, logState, random);
            for (int i = 1; i <= offset;     i++) { BlockPos b = extTop.above(-1).relative(dir1, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
            for (int i = 1; i <= offset - 1; i++) { BlockPos b = extTop.above(-2).relative(dir2, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }

        } else if (isDarkOak) {
            // Very dense multi-head canopy; crown starts at above(0) so the
            // trunk tip is inside the main crown rather than exposed above it.
            int offset = 5 + random.nextInt(3);
            Direction dir1 = HORIZONTALS[random.nextInt(4)];
            Direction dir2 = dir1.getOpposite();
            Direction dir3 = dir1.getClockWise();

            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 5+v, 7+v, 9+v, 9+v, 7+v, 5+v, 3 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-1).relative(dir1, offset),
                         new int[]{ 4+v, 6+v, 7+v, 6+v, 4+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-2).relative(dir2, offset - 1),
                         new int[]{ 3+v, 5+v, 6+v, 5+v, 3+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-1).relative(dir3, offset),
                         new int[]{ 3, 5+v, 6+v, 5+v, 3 }, crownLeaf, logState, random);
            for (int i = 1; i <= offset;     i++) { BlockPos b = extTop.above(-1).relative(dir1, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
            for (int i = 1; i <= offset - 1; i++) { BlockPos b = extTop.above(-2).relative(dir2, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
            for (int i = 1; i <= offset;     i++) { BlockPos b = extTop.above(-1).relative(dir3, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }

        } else if (isPaleOak) {
            // Eerie asymmetric spread: crown at above(0) so trunk doesn't poke
            // above the canopy edge.  Wide offsets exaggerate the unbalanced silhouette.
            int offset = 6 + random.nextInt(3);
            Direction dir1 = HORIZONTALS[random.nextInt(4)];
            Direction dir2 = dir1.getOpposite();

            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 4+v, 7+v, 8+v, 8+v, 6+v, 4+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(0).relative(dir1, offset),
                         new int[]{ 3+v, 6+v, 7+v, 6+v, 4+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-2).relative(dir2, offset - 2),
                         new int[]{ 2, 4+v, 5+v, 5+v, 3 }, crownLeaf, logState, random);
            for (int i = 1; i <= offset;     i++) { BlockPos b = extTop.above(0).relative(dir1, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
            for (int i = 1; i <= offset - 2; i++) { BlockPos b = extTop.above(-2).relative(dir2, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }

        } else if (isBirch) {
            // Crown wraps trunk top: starts 4 below extTop so no bare trunk visible.
            placeLoggedCluster(level, extTop.above(-4),
                         new int[]{ 1, 2, 3+v, 4+v, 4+v, 3+v, 3, 2, 1 }, crownLeaf, logState, random);

        } else if (isConifer) {
            // The cone begins directly above the MEGA_SPRUCE's original canopy top
            // and ascends through the full extension, so the trunk is always inside foliage.
            // Radius is capped at 6 so every leaf is within 6 hops of the trunk-log column.
            //
            // A disc no wider than the trunk it is centred on places nothing at all: isOpen
            // refuses logs, and this trunk is radius 2. The taper used to fall to 2 and then
            // 1 while there was still trunk under it, so the top six blocks got no leaves and
            // the tree came out a bare pole wearing a one-block tuft. Below the trunk's top
            // the disc is held wide enough to clear it; above it, where there is no trunk
            // left to hide, it closes to a point.
            int baseR  = 6 + v;  // max 6 or 7, but cap below ensures ≤ 6
            int coneH  = extension + 3;
            int startY = -(extension - 1);
            for (int layer = 0; layer < coneH; layer++) {
                int y = startY + layer;
                int r = y <= 0
                    ? Math.max(extRadius + 1, Math.min(6, baseR - layer / 3))
                    : Math.max(1, extRadius + 1 - y);
                placeDisc(level, extTop.above(y), r, crownLeaf, random);
            }

        } else if (isJungle) {
            // Two large canopies with a generous offset so they read as separate
            // emergent crowns rather than one merged blob.
            int offset = 7 + random.nextInt(3);  // 7-9: clears the radius-6 main crown
            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 4+v, 6+v, 6, 6, 6, 5+v, 3 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-1).relative(HORIZONTALS[random.nextInt(4)], offset),
                         new int[]{ 3, 5+v, 6+v, 5+v, 3 }, crownLeaf, logState, random);

        } else if (isMangrove) {
            // Two laterally displaced crowns; stacking them vertically with no offset
            // produces a single merged blob.  A branch log connects to the secondary.
            int offset = 3 + random.nextInt(2);
            Direction dir = HORIZONTALS[random.nextInt(4)];

            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 3+v, 5+v, 5+v, 4+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-2).relative(dir, offset),
                         new int[]{ 2, 4+v, 4+v, 3+v, 2 }, crownLeaf, logState, random);
            for (int i = 1; i <= offset; i++) {
                BlockPos b = extTop.above(-2).relative(dir, i);
                if (isOpen(level, b)) setGuarded(level, b, logState, 4);
            }

        } else {
            // Oak (and azalea): three spreading heads.  Main at above(0) so the
            // log post connects directly to the trunk without a gap.
            int offset = 5 + random.nextInt(3);
            Direction dir1 = HORIZONTALS[random.nextInt(4)];
            Direction dir2 = dir1.getOpposite();

            placeLoggedCluster(level, extTop.above(0),
                         new int[]{ 4+v, 6, 6, 6, 5+v, 3+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-1).relative(dir1, offset),
                         new int[]{ 3+v, 5+v, 6+v, 5+v, 3+v, 2 }, crownLeaf, logState, random);
            placeLoggedCluster(level, extTop.above(-3).relative(dir2, offset - 2),
                         new int[]{ 3, 4+v, 5+v, 4+v, 3, 2 }, crownLeaf, logState, random);
            for (int i = 1; i <= offset;     i++) { BlockPos b = extTop.above(-1).relative(dir1, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
            for (int i = 1; i <= offset - 2; i++) { BlockPos b = extTop.above(-3).relative(dir2, i); if (isOpen(level, b)) setGuarded(level, b, logState, 4); }
        }
    }

    // ── Ancient halo ─────────────────────────────────────────────────────────

    private static List<Conversion> buildAncientHalo(LevelAccessor level,
                                                      List<Conversion> base) {
        List<Conversion> extensions = new ArrayList<>();
        Set<BlockPos>    occupied   = new HashSet<>();

        for (Conversion c : base) occupied.add(c.pos());

        for (Conversion c : base) {
            if (c.state().getValue(LeafStairsBlock.STAIRS_SHAPE) != StairsShape.STRAIGHT) continue;

            Direction outward = c.state().getValue(LeafStairsBlock.HORIZONTAL_FACING).getOpposite();
            BlockPos  extPos  = c.pos().relative(outward);

            if (!isOpen(level, extPos)) continue;
            if (!occupied.add(extPos)) continue;

            // A leaf's distance carries out one further, and a leaf already at the edge of what
            // its log holds has no halo to give. A mushroom's or fungus's cap stairs are not
            // leaves and have no distance: nothing decays, so the halo is simply one more ring.
            BlockState extended = c.state();
            if (extended.hasProperty(LeavesBlock.DISTANCE)) {
                int dist = extended.getValue(LeavesBlock.DISTANCE);
                if (dist >= 6) continue;
                extended = extended.setValue(LeavesBlock.DISTANCE, dist + 1);
            }

            extensions.add(new Conversion(extPos, extended));
        }

        return extensions;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    /**
     * Places one horizontal disc layer of leaves at {@code centre}.
     * Outer-ring blocks (within the last pixel of radius {@code r}) are randomly
     * skipped ~35 % of the time, giving the jagged Minecraft leaf-edge appearance.
     */
    private static void placeDisc(LevelAccessor level, BlockPos centre, int r,
                                   BlockState leaf, RandomSource random) {
        int r2     = r * r;
        int inner2 = (r - 1) * (r - 1);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r2) continue;
                if (d2 > inner2 && random.nextFloat() < 0.35f) continue; // sparse edge
                BlockPos p = centre.offset(dx, 0, dz);
                if (isOpen(level, p)) setGuarded(level, p, leaf, 4);
            }
        }
    }

    /**
     * Stacks one disc per {@code radii} entry upward from {@code base};
     * {@code radii[0]} is the bottom layer, so the array is the crown profile.
     */
    private static void placeCluster(LevelAccessor level, BlockPos base,
                                     int[] radii, BlockState leaf, RandomSource random) {
        for (int dy = 0; dy < radii.length; dy++) {
            if (radii[dy] <= 0) continue;
            placeDisc(level, base.above(dy), radii[dy], leaf, random);
        }
    }

    /**
     * Like {@link #placeCluster} but adds a vertical log post through the cluster
     * centre and caps every layer's radius at 6.
     *
     * <p>Leaf distance propagates outward from logs, and a leaf survives only when
     * it can reach a log within 6 hops. The central post is a permanent anchor
     * (logs never decay regardless of trunk connectivity), so every leaf within
     * horizontal radius 6 of the post is guaranteed distance &le; 6 and will not
     * decay. Capping radius at 6 enforces this.</p>
     */
    private static void placeLoggedCluster(LevelAccessor level, BlockPos base,
                                            int[] radii, BlockState leaf, BlockState log,
                                            RandomSource random) {
        // Vertical log post through the full cluster height.
        for (int dy = 0; dy < radii.length; dy++) {
            BlockPos lp    = base.above(dy);
            BlockState cur = stateAt(level, lp);
            if (cur.isAir() || (cur.is(BlockTags.LEAVES) && !cur.getValue(LeavesBlock.PERSISTENT))) {
                setGuarded(level, lp, log, 4);
            }
        }
        // Leaves: radius capped at 6 so no leaf is ever > 6 horizontal hops from the post.
        for (int dy = 0; dy < radii.length; dy++) {
            int r = Math.min(radii[dy], 6);
            if (r > 0) placeDisc(level, base.above(dy), r, leaf, random);
        }
    }

    private static Block dominant(Map<Block, Integer> counts) {
        return counts.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse(null);
    }

    /**
     * Free for foliage. Positions outside the worldgen reach limit answer false rather than being
     * read: every caller treats false as "leave it alone", so the limit turns into "do not touch
     * another chunk's business" without any of them having to know about it.
     */
    /**
     * Reads a block, or reports air for anything outside the worldgen reach limit.
     *
     * <p>Air is the answer that makes every caller do nothing: surveys stop counting it, stair
     * detection stops converting it. Guarding here rather than at each of the call sites is what
     * makes the budget total - the class simply cannot see past its own boundary, so no future
     * radius or offset can wander over it.
     */
    /** A tree's own logs and leaves, as distinct from a neighbour's reaching into the same box. */
    record OwnTree(Set<BlockPos> logs, Set<BlockPos> leaves) {}

    /**
     * The tree standing at {@code origin}: the logs joined to its trunk, and the leaves those logs
     * hold up. A leaf is this tree's unless its own distance, the game's account of how far it is
     * from the log that keeps it alive, is shorter than the walk out from this tree's logs: then a
     * nearer log, a neighbour's, holds it, and it is left alone. A distance longer than the walk is
     * this tree's leaf with a number not yet brought up to date, as one just turned to a stair is.
     */
    static OwnTree ownTree(LevelAccessor level, BlockPos origin, BlockPos min, BlockPos max) {
        BoundingBox box = BoundingBox.fromCorners(min, max);
        Set<BlockPos> logs = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (stateAt(level, origin).is(BlockTags.LOGS)) {
            logs.add(origin.immutable());
            queue.add(origin.immutable());
        }
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (!box.isInside(next) || logs.contains(next)) continue;
                if (!stateAt(level, next).is(BlockTags.LOGS)) continue;
                BlockPos kept = next.immutable();
                logs.add(kept);
                queue.add(kept);
            }
        }

        Set<BlockPos> leaves = new HashSet<>();
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(logs);
        Map<BlockPos, Integer> steps = new HashMap<>();
        for (BlockPos log : logs) steps.put(log, 0);
        // Corners and edges as well as faces: an azalea's blob of a crown has leaves joined to the
        // rest only at a corner, and a walk along faces alone left them hanging where the old crown
        // was. A step this way is never longer than the game's own count, so the distance test
        // below still only leaves a leaf behind when a neighbour's log is plainly nearer.
        while (!frontier.isEmpty()) {
            BlockPos at = frontier.poll();
            int step = steps.get(at) + 1;
            for (BlockPos cursor : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                BlockPos next = cursor.immutable();
                if (!box.isInside(next) || steps.containsKey(next)) continue;
                BlockState state = stateAt(level, next);
                if (!state.is(BlockTags.LEAVES) || state.getValue(LeavesBlock.PERSISTENT)) continue;
                if (state.getValue(LeavesBlock.DISTANCE) < step) continue;
                leaves.add(next);
                steps.put(next, step);
                frontier.add(next);
            }
        }
        return new OwnTree(logs, leaves);
    }

    /**
     * What hung from blocks that have just been taken away - vines, a mangrove's propagules, a
     * fungus's weeping vines - taken away with them, a hanging length at a time.
     */
    static void dropUnsupported(LevelAccessor level, Set<BlockPos> removed) {
        if (!(level instanceof net.minecraft.world.level.LevelReader reader)) return;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos pos : removed) for (Direction direction : Direction.values()) queue.add(pos.relative(direction));
        Set<BlockPos> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            if (!seen.add(at) || !reachableAround(at)) continue;
            BlockState state = level.getBlockState(at);
            if (!(state.is(Blocks.VINE) || state.is(Blocks.MANGROVE_PROPAGULE)
                    || state.is(Blocks.WEEPING_VINES) || state.is(Blocks.WEEPING_VINES_PLANT))) continue;
            if (state.canSurvive(reader, at)) continue;
            setGuarded(level, at, Blocks.AIR.defaultBlockState(), 4);
            queue.add(at.below());
            for (Direction side : Direction.Plane.HORIZONTAL) queue.add(at.relative(side));
        }
    }

    /** Whether a block and everything beside it may be read, which is what asking if it survives does. */
    private static boolean reachableAround(BlockPos pos) {
        if (!AncientTrees.reachable(pos)) return false;
        for (Direction direction : Direction.values()) if (!AncientTrees.reachable(pos.relative(direction))) return false;
        return true;
    }

    static BlockState stateAt(LevelAccessor level, BlockPos pos) {
        if (!AncientTrees.reachable(pos)) return Blocks.AIR.defaultBlockState();

        return level.getBlockState(pos);
    }

    private static boolean isOpen(LevelAccessor level, BlockPos pos) {
        if (!AncientTrees.reachable(pos)) return false;

        BlockState s = level.getBlockState(pos);
        return !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !isCapOrStem(s);
    }

    /**
     * The one place this class writes to the world, so the reach limit only has to be enforced once.
     *
     * <p>Amplified crowns are assembled from offsets and radii scattered across a dozen species
     * branches - an acacia's secondary umbrella alone lands eleven out with a radius-eight cluster on
     * it - and auditing every one of those sums by hand is the kind of arithmetic that is right until
     * somebody adds a species. Funnelling the writes is what makes the bound hold regardless.
     */
    static boolean setGuarded(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        if (!AncientTrees.reachable(pos)) return false;

        // Every write here asks for the clients to be told, even the ones whose callers pass
        // UPDATE_INVISIBLE. A chunk that has not been sent to anybody yet ignores the bit, so
        // worldgen pays nothing for it; a chunk that has been sent is only told when it is asked,
        // and the amplifier used to ask for nothing. That is a tree with holes in it, or a crown
        // hanging in the air, for as long as the chunk stays loaded: 110 blocks of a 746 block
        // ancient oak, measured, until something made the chunk reload.
        AncientTrees.wrote(pos);

        return level.setBlock(pos, state, flags | Block.UPDATE_CLIENTS);
    }
}
