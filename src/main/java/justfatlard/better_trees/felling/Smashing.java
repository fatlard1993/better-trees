package justfatlard.better_trees.felling;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import justfatlard.better_trees.LeafKinship;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Which smaller trees a falling one brings down with it: those its wood strikes, or its trunk goes
 * through or comes down on the crown of, that weigh no more than one part in {@value #TIMES} of it.
 *
 * <p>Only what would itself be felled as a tree ({@link Tree#find}), so a log cabin, a treehouse and a
 * planted hedge stand and stop the fall as ever, and only where every block of it may be broken by
 * whoever cut the big one. It goes whole or not at all: half of one would leave a crown on nothing.
 */
final class Smashing {
	private Smashing() {}

	static final int TIMES = 3;
	/** As far through a crown as decay looks for the wood that holds it. */
	private static final int LEAF_REACH = 6;

	private final Map<BlockPos, Smash> judged = new HashMap<>();
	private final List<Smash> smashes = new ArrayList<>();

	static List<Smash> of(ServerLevel level, Tree tree, BlockPos cut, Map<BlockPos, BlockPos> turned, Set<BlockPos> trunk,
			Vec3 pivot, Vec3 axis, int ticks, BiPredicate<BlockPos, BlockState> mayBreak) {
		Smashing smashing = new Smashing();
		for (BlockPos log : tree.logs.keySet()) {
			boolean heavy = trunk.contains(log);
			List<BlockPos> arc = Felling.arc(log, pivot, axis);
			for (int step = 0; step < arc.size(); step++) {
				smashing.touch(level, tree, cut, arc.get(step), heavy, ticks * (step + 1) / (arc.size() + 1), mayBreak);
			}
			// Where it lies, and what it would settle down onto from there.
			BlockPos.MutableBlockPos at = turned.get(log).mutable();
			for (int down = 0; down <= Felling.DEEPEST; down++) {
				if (!level.hasChunkAt(at)) break;
				smashing.touch(level, tree, cut, at.immutable(), heavy, ticks, mayBreak);
				if (!heavy || !tree.has(at) && smashing.judged.get(at) == null && !Felling.open(level, at)) break;
				at.move(Direction.DOWN);
			}
		}
		return smashing.smashes;
	}

	private void touch(ServerLevel level, Tree tree, BlockPos cut, BlockPos at, boolean heavy, int tick, BiPredicate<BlockPos, BlockState> mayBreak) {
		if (at.equals(cut) || tree.has(at) || !level.hasChunkAt(at)) return;
		if (judged.containsKey(at)) {
			Smash known = judged.get(at);
			if (known != null) known.at = Math.min(known.at, tick);
			return;
		}
		BlockState there = level.getBlockState(at);
		boolean leaf = there.getBlock() instanceof LeavesBlock;
		if (!(there.is(BlockTags.LOGS) || heavy && leaf && !there.getValue(LeavesBlock.PERSISTENT))) return;
		BlockPos wood = leaf ? holds(level, tree, cut, at, there) : at;
		if (wood != null) judge(level, tree, cut, wood, tick, mayBreak);
		judged.putIfAbsent(at, null);
	}

	/** The nearest wood holding this leaf that is none of the falling tree's, or null, which every leaf looked through shares. */
	private BlockPos holds(ServerLevel level, Tree tree, BlockPos cut, BlockPos leaf, BlockState state) {
		Map<BlockPos, Integer> steps = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		steps.put(leaf, 1);
		queue.add(leaf);
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			for (Direction side : Direction.values()) {
				BlockPos next = at.relative(side);
				if (steps.containsKey(next) || next.equals(cut) || tree.has(next) || !level.hasChunkAt(next)) continue;
				BlockState there = level.getBlockState(next);
				if (!LeafKinship.keeps(state, there)) continue;
				if (there.is(BlockTags.LOGS)) return next;
				if (!(there.getBlock() instanceof LeavesBlock) || steps.get(at) >= LEAF_REACH) continue;
				steps.put(next, steps.get(at) + 1);
				queue.add(next);
			}
		}
		return null;
	}

	private void judge(ServerLevel level, Tree tree, BlockPos cut, BlockPos wood, int tick, BiPredicate<BlockPos, BlockState> mayBreak) {
		if (judged.containsKey(wood)) {
			Smash known = judged.get(wood);
			if (known != null) known.at = Math.min(known.at, tick);
			return;
		}
		// Down to its foot: the lowest upright log of the wood joined to this one.
		String species = LeafKinship.speciesOf(level.getBlockState(wood));
		Set<BlockPos> joined = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		joined.add(wood);
		queue.add(wood);
		BlockPos foot = null;
		// More wood than this and it is past being smashed.
		double most = tree.weight() / TIMES;
		while (!queue.isEmpty() && joined.size() <= most) {
			BlockPos at = queue.poll();
			BlockState there = level.getBlockState(at);
			if ((foot == null || at.getY() < foot.getY()) && (!there.hasProperty(BlockStateProperties.AXIS)
					|| there.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y)) {
				foot = at;
			}
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
				BlockPos next = at.offset(dx, dy, dz);
				if (next.equals(cut) || tree.has(next) || !level.hasChunkAt(next)) continue;
				BlockState state = level.getBlockState(next);
				if (species != null && state.is(BlockTags.LOGS) && species.equals(LeafKinship.speciesOf(state)) && joined.add(next)) queue.add(next);
			}
		}
		for (BlockPos log : joined) judged.put(log, null);
		if (foot == null || species == null || joined.size() > most) return;
		BlockState footState = level.getBlockState(foot);
		Tree small = Tree.find(level, foot, footState).tree();
		if (small == null || small.weight() + 1 > most) return;
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		blocks.put(foot, footState);
		blocks.putAll(small.logs);
		blocks.putAll(small.nests);
		blocks.putAll(small.leaves);
		for (Map.Entry<BlockPos, BlockState> block : blocks.entrySet()) {
			if (tree.has(block.getKey()) || block.getKey().equals(cut) || !mayBreak.test(block.getKey(), block.getValue())) return;
		}
		Smash smash = new Smash(blocks, small.weight() + 1, tick);
		for (BlockPos at : blocks.keySet()) judged.put(at, smash);
		smashes.add(smash);
	}
}
