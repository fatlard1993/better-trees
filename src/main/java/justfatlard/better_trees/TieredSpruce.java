package justfatlard.better_trees;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The ancient spruce that stands in tiers: a trunk of four logs, bare at the foot, under a cone of
 * skirts that each flare out over the one above and close to a single leaf at the tip.
 */
public final class TieredSpruce {
    /** Bare trunk under the lowest skirt. */
    public static final int FOOT = 4;
    private static final int TIER = 3;
    private static final int FEWEST_TIERS = 7;
    private static final int MOST_TIERS = 9;
    private static final double WIDEST = 6.3;
    /** How far each layer of a tier is drawn in from the cone, its skirt first. */
    private static final double[] DRAWN_IN = {0, 0.9, 1.7};
    private static final float RAGGED = 0.18f;
    /** A leaf further than this from a log, block by block, decays. */
    private static final int HELD = LeavesBlock.DECAY_DISTANCE - 1;
    private static final int DEEPEST_ROOT = 5;

    private TieredSpruce() {}

    /** Grows one whose trunk has its north-west log at {@code origin}, where nothing may be standing. */
    static void grow(LevelAccessor level, BlockPos origin, RandomSource random) {
        int tiers = FEWEST_TIERS + random.nextInt(MOST_TIERS - FEWEST_TIERS + 1);
        int cone = tiers * TIER + 2;
        BlockPos foot = origin.above(FOOT);

        Set<BlockPos> logs = new HashSet<>();
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                for (int y = 0; y < FOOT + cone - 2; y++) logs.add(origin.offset(dx, y, dz));
                // On a slope the ground falls away under some of the four.
                for (int down = 1; down <= DEEPEST_ROOT; down++) {
                    BlockPos root = origin.offset(dx, -down, dz);
                    if (!isFree(level, root)) break;
                    logs.add(root);
                }
            }
        }
        // Boughs in the widest skirt, whose corners the trunk alone is too far away to hold.
        for (int i = 0; i <= 1; i++) {
            logs.add(foot.offset(-1, 0, i));
            logs.add(foot.offset(2, 0, i));
            logs.add(foot.offset(i, 0, -1));
            logs.add(foot.offset(i, 0, 2));
        }
        logs.removeIf(pos -> !isFree(level, pos) && !isLooseLeaf(LeafStairsProcessor.stateAt(level, pos)));

        Set<BlockPos> crown = new HashSet<>();
        int reach = (int) Math.ceil(WIDEST);
        for (int y = 0; y < cone; y++) {
            double taper = WIDEST - (WIDEST - 1) * y / (cone - 1);
            double radius = Math.max(0.75, taper - DRAWN_IN[y % TIER]);
            for (int dx = -reach; dx <= reach + 1; dx++) {
                for (int dz = -reach; dz <= reach + 1; dz++) {
                    double out = Math.hypot(dx - 0.5, dz - 0.5);
                    if (out > radius) continue;
                    if (radius > 2 && out > radius - 0.6 && random.nextFloat() < RAGGED) continue;
                    crown.add(foot.offset(dx, y, dz));
                }
            }
        }
        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) crown.add(foot.offset(dx, cone, dz));
        crown.add(foot.above(cone + 1));
        crown.removeIf(pos -> logs.contains(pos) || !isFree(level, pos));

        for (BlockPos log : logs) LeafStairsProcessor.setGuarded(level, log, Blocks.SPRUCE_LOG.defaultBlockState(), 4);
        for (Map.Entry<BlockPos, Integer> leaf : held(logs, crown).entrySet()) {
            LeafStairsProcessor.setGuarded(level, leaf.getKey(),
                Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, leaf.getValue()), 4);
        }
    }

    /** The leaves the logs can hold up, each with its distance from the nearest. */
    private static Map<BlockPos, Integer> held(Set<BlockPos> logs, Set<BlockPos> crown) {
        Map<BlockPos, Integer> held = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(logs);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            int distance = held.getOrDefault(at, 0) + 1;
            if (distance > HELD) continue;
            for (Direction direction : Direction.values()) {
                BlockPos next = at.relative(direction);
                if (!crown.contains(next) || held.containsKey(next)) continue;
                held.put(next, distance);
                queue.add(next);
            }
        }
        return held;
    }

    private static boolean isFree(LevelAccessor level, BlockPos pos) {
        BlockState state = LeafStairsProcessor.stateAt(level, pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    private static boolean isLooseLeaf(BlockState state) {
        return state.is(BlockTags.LEAVES) && !state.getValue(LeavesBlock.PERSISTENT);
    }
}
