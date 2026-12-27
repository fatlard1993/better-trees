package justfatlard.better_trees.felling;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import justfatlard.better_trees.LeafKinship;
import justfatlard.better_trees.Main;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The tree a cut log belongs to: every log of its species standing on or above the cut and joined to
 * it, and every leaf those logs hold that no other tree holds as closely.
 *
 * <p>Found before anything is touched, and refused rather than guessed at. A felled tree that turns
 * out to have been somebody's log cabin cannot be put back, while a tree that will not fell is
 * merely chopped the way it always was. So it is a tree only when it looks like nothing else:
 *
 * <ul>
 * <li>its logs touch nothing but air, leaves, other logs, plants and mushrooms, natural ground
 * (soil, grass, moss, mud, sand, gravel, clay, snow), cocoa and mangrove roots, so
 * a log built into planks, glass or stone (a treehouse floor, a cabin wall) stops it, and so does
 * a creaking heart or a beehive somebody hung there. A bee nest, which grows on trees, falls with
 * it, and a cobweb, which spiders spin on them, comes down with it ({@link HangingWebs});</li>
 * <li>it wears a crown of natural leaves, which no player can place: a leaf put down by hand is
 * persistent, so a bare log pillar, or a tree somebody has hedged with leaves of their own, is
 * not felled;</li>
 * <li>it stands on anything but a log on its side, which makes it a limb standing up off a tree
 * already fallen;</li>
 * <li>every block of it has been seen. A tree reaching into a chunk that is not loaded is not
 * known to be a tree, and nothing on the tick thread loads one to find out.</li>
 * </ul>
 *
 * <p>Leaves are counted by the rule they decay by, the mod's own: a leaf is held up only by wood of
 * its own species within six leaves of it. Where a neighbour of the same kind could hold it too, as in
 * any forest whose crowns touch, the leaf goes with whichever wood is nearer, and stays when they are
 * as near as each other. So the crown splits along the seam between the trees, and what stands is
 * still held: a leaf nearer the neighbour is reached through leaves nearer it too.
 */
public final class Tree {
	/** Vanilla's reach for leaf support: a leaf further than this from its wood decays. */
	private static final int LEAF_REACH = 6;
	/** Fewer natural leaves than this and it is a post with a few leaves near it, not a crown. */
	private static final int LEAST_CROWN = 4;

	/** Why a cut log did not bring a tree down. */
	public enum Refusal {
		/** Nothing of a tree above the cut: the last log, a lone one, or a build. Said to nobody. */
		NOT_A_TREE,
		/** Reaches into a chunk that is not loaded. Said to nobody; chopping it is as ever. */
		UNSEEN
	}

	/** Every log that falls, the cut one excepted, with the state it had. */
	public final Map<BlockPos, BlockState> logs;
	/** Every leaf that falls with it. */
	public final Map<BlockPos, BlockState> leaves;
	/** The bee nests hanging off its logs, which fall with it. */
	public final Map<BlockPos, BlockState> nests;
	/** The highest block of it above the cut. */
	public final int height;

	private Tree(Map<BlockPos, BlockState> logs, Map<BlockPos, BlockState> leaves, Map<BlockPos, BlockState> nests, int height) {
		this.logs = logs;
		this.leaves = leaves;
		this.nests = nests;
		this.height = height;
	}

	/** What a leaf weighs beside a log. */
	static final double LEAF_WEIGHS = 0.15;

	/** What it weighs, in logs. */
	double weight() {
		return logs.size() + LEAF_WEIGHS * leaves.size();
	}

	/** Whether a position is part of this tree (the cut log is not). */
	public boolean has(BlockPos pos) {
		return logs.containsKey(pos) || leaves.containsKey(pos) || nests.containsKey(pos);
	}

	/** Either a tree, or the reason there is none. */
	public record Found(Tree tree, Refusal refusal) {}

	/**
	 * However big or old it is. A tree's size is bounded by what grew, so nothing here counts: a
	 * build is stopped by the first log of it found touching something no tree grows against, before
	 * the rest of it is walked.
	 *
	 * @param cut      where the log was, already broken
	 * @param cutState what it was
	 */
	public static Found find(ServerLevel level, BlockPos cut, BlockState cutState) {
		String species = LeafKinship.speciesOf(cutState);
		if (species == null) return refused(Refusal.NOT_A_TREE);
		// Standing on a log on its side, it is a limb of a tree already fallen, standing up off its trunk.
		BlockState under = level.getBlockState(cut.below());
		if (under.is(BlockTags.LOGS) && under.hasProperty(BlockStateProperties.AXIS)
				&& under.getValue(BlockStateProperties.AXIS) != Direction.Axis.Y) {
			return refused(Refusal.NOT_A_TREE);
		}

		// The logs: joined by any of the 26 neighbours, since a fancy oak's or an acacia's branches
		// step out diagonally, and never below the cut, so what is under it stays as a stump. Each
		// touches nothing built against it; the cut's own level may stand on anything: it is the ground.
		Map<BlockPos, BlockState> logs = new LinkedHashMap<>();
		Map<BlockPos, BlockState> nests = new LinkedHashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(cut);
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
				BlockPos next = at.offset(dx, dy, dz);
				if (next.getY() < cut.getY() || next.equals(cut) || logs.containsKey(next)) continue;
				if (!level.hasChunkAt(next)) return refused(Refusal.UNSEEN);
				BlockState state = level.getBlockState(next);
				if (!state.is(BlockTags.LOGS) || !species.equals(LeafKinship.speciesOf(state))) continue;
				for (Direction side : Direction.values()) {
					if (side == Direction.DOWN && next.getY() == cut.getY()) continue;
					BlockPos against = next.relative(side);
					if (against.equals(cut)) continue;
					if (!level.hasChunkAt(against)) return refused(Refusal.UNSEEN);
					BlockState there = level.getBlockState(against);
					if (there.is(Blocks.BEE_NEST)) nests.put(against.immutable(), there);
					else if (!natural(there)) return refused(Refusal.NOT_A_TREE);
				}
				logs.put(next, state);
				queue.add(next);
			}
		}
		if (logs.isEmpty()) return refused(Refusal.NOT_A_TREE);

		// The leaves within reach of its logs, kin to them.
		Map<BlockPos, Integer> near = new HashMap<>();
		Map<BlockPos, BlockState> leafStates = new HashMap<>();
		for (Map.Entry<BlockPos, BlockState> log : logs.entrySet()) {
			for (Direction side : Direction.values()) {
				BlockPos next = log.getKey().relative(side);
				if (near.containsKey(next) || !level.hasChunkAt(next)) continue;
				BlockState state = level.getBlockState(next);
				if (!(state.getBlock() instanceof LeavesBlock) || !LeafKinship.keeps(state, log.getValue())) continue;
				near.put(next, 1);
				leafStates.put(next, state);
				queue.add(next);
			}
		}
		Refusal unseen = spread(level, queue, near, leafStates, LEAF_REACH * 2);
		if (unseen != null) return refused(unseen);

		// How far each of them is from kin wood that is not falling, counted out through kin leaves
		// exactly as decay counts it. Anything twice the reach out cannot hold a leaf within reach of
		// the tree, so the region searched above is enough.
		Map<BlockPos, Integer> held = new HashMap<>();
		for (Map.Entry<BlockPos, BlockState> leaf : leafStates.entrySet()) {
			for (Direction side : Direction.values()) {
				BlockPos next = leaf.getKey().relative(side);
				if (next.equals(cut) || logs.containsKey(next) || !level.hasChunkAt(next)) continue;
				BlockState wood = level.getBlockState(next);
				if (!wood.is(BlockTags.PREVENTS_NEARBY_LEAF_DECAY) || !LeafKinship.keeps(leaf.getValue(), wood)) continue;
				if (held.putIfAbsent(leaf.getKey(), 1) == null) queue.add(leaf.getKey());
			}
		}
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			int distance = held.get(at);
			if (distance >= LEAF_REACH) continue;
			BlockState leaf = leafStates.get(at);
			for (Direction side : Direction.values()) {
				BlockPos next = at.relative(side);
				BlockState other = leafStates.get(next);
				if (other == null || held.containsKey(next) || !LeafKinship.keeps(other, leaf)) continue;
				held.put(next, distance + 1);
				queue.add(next);
			}
		}

		Map<BlockPos, BlockState> leaves = new LinkedHashMap<>();
		int natural = 0;
		for (Map.Entry<BlockPos, Integer> leaf : near.entrySet()) {
			Integer standing = held.get(leaf.getKey());
			if (leaf.getValue() > LEAF_REACH || standing != null && standing <= leaf.getValue()) continue;
			BlockState state = leafStates.get(leaf.getKey());
			// A leaf put down by hand on this tree: somebody's hedge, or their treehouse. Leave it all.
			if (state.getValue(LeavesBlock.PERSISTENT)) return refused(Refusal.NOT_A_TREE);
			leaves.put(leaf.getKey(), state);
			natural++;
		}
		if (natural < LEAST_CROWN) return refused(Refusal.NOT_A_TREE);

		int top = cut.getY();
		for (BlockPos pos : logs.keySet()) top = Math.max(top, pos.getY());
		for (BlockPos pos : leaves.keySet()) top = Math.max(top, pos.getY());
		for (BlockPos pos : nests.keySet()) top = Math.max(top, pos.getY());
		return new Found(new Tree(logs, leaves, nests, top - cut.getY() + 1), null);
	}

	/**
	 * Out through kin leaves from what is queued, counting the steps, as far as {@code reach}.
	 *
	 * @return why it stopped short, or null
	 */
	private static Refusal spread(ServerLevel level, ArrayDeque<BlockPos> queue, Map<BlockPos, Integer> steps,
			Map<BlockPos, BlockState> states, int reach) {
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			int distance = steps.get(at);
			if (distance >= reach) continue;
			BlockState leaf = states.get(at);
			for (Direction side : Direction.values()) {
				BlockPos next = at.relative(side);
				if (steps.containsKey(next)) continue;
				if (!level.hasChunkAt(next)) {
					// Only a leaf the tree could be holding has to be seen; one further out is the
					// neighbour's business.
					if (distance < LEAF_REACH) return Refusal.UNSEEN;
					continue;
				}
				BlockState state = level.getBlockState(next);
				if (!(state.getBlock() instanceof LeavesBlock) || !LeafKinship.keeps(state, leaf)) continue;
				steps.put(next, distance + 1);
				states.put(next, state);
				queue.add(next);
			}
		}
		return null;
	}

	/**
	 * Whether a tree could have grown against this, rather than somebody built it there: the ground it
	 * grows in, whatever grows beside it, and what grows on it. Stone stays out, since a stone against a
	 * log is as often a wall as a cliff, and a wall cannot be put back.
	 *
	 * <p>The ground is named by vanilla's {@code substrate_overworld} (dirt, grass, podzol, mycelium,
	 * moss, mud) rather than {@code dirt}, which 26.x narrowed to plain, coarse and rooted dirt, so a
	 * trunk with a grassy bank against it was taken for a build.
	 */
	private static boolean natural(BlockState state) {
		return state.isAir()
			|| state.canBeReplaced()
			|| state.getBlock() instanceof LeavesBlock
			|| state.is(BlockTags.LOGS)
			|| state.is(BlockTags.SUBSTRATE_OVERWORLD)
			|| state.is(BlockTags.SAND)
			|| state.is(Blocks.GRAVEL)
			|| state.is(Blocks.CLAY)
			|| state.is(Blocks.SNOW_BLOCK)
			|| state.is(Blocks.POWDER_SNOW)
			|| state.is(BlockTags.REPLACEABLE_BY_TREES)
			|| plant(state)
			|| state.getBlock() instanceof CocoaBlock
			|| state.is(Blocks.MANGROVE_ROOTS)
			|| state.is(Blocks.MUDDY_MANGROVE_ROOTS)
			|| state.is(Blocks.COBWEB);
	}

	/** Plants the game does not build on its own plant block, other mods' among them. */
	private static final TagKey<Block> PLANTS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Main.MOD_ID, "plants"));

	/** Whether this is something growing: a flower, a fern, a crop, a sapling. Never a build, and nothing a log cannot crush. */
	static boolean plant(BlockState state) {
		return state.getBlock() instanceof VegetationBlock || state.is(PLANTS);
	}

	private static Found refused(Refusal why) {
		return new Found(null, why);
	}
}
