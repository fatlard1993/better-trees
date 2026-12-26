package justfatlard.better_trees.felling;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The cobwebs a tree takes with it. A web strung to a tree comes away with it unless something else
 * still holds it on two sides, which is what a spider needs to string one, and so on out through the
 * webs strung to that one. Webs left holding only each other come away too.
 */
public final class HangingWebs {
	private HangingWebs() {}

	/** A tangle bigger than this is somebody's build or a mineshaft's, and what is past it counts as holding. */
	private static final int MOST = 256;

	/**
	 * @param going what is about to leave the world, or nothing if it already has
	 * @param from  the places the webs were strung to
	 */
	static List<BlockPos> of(ServerLevel level, Predicate<BlockPos> going, Iterable<BlockPos> from) {
		Set<BlockPos> tangle = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos at : from) reach(level, at, tangle, queue);
		if (tangle.isEmpty()) return List.of();
		ArrayDeque<BlockPos> strung = new ArrayDeque<>(tangle);
		while (!queue.isEmpty()) reach(level, queue.poll(), tangle, queue);

		Set<BlockPos> torn = new HashSet<>();
		while (!strung.isEmpty()) {
			BlockPos web = strung.poll();
			if (torn.contains(web) || held(level, web, going, torn, true) >= 2) continue;
			torn.add(web);
			for (Direction side : Direction.values()) if (tangle.contains(web.relative(side))) strung.add(web.relative(side));
		}

		Set<BlockPos> standing = new HashSet<>();
		for (BlockPos web : tangle) {
			if (!torn.contains(web) && (held(level, web, going, torn, false) > 0 || leadsOut(level, web, tangle))) {
				standing.add(web);
				queue.add(web);
			}
		}
		while (!queue.isEmpty()) {
			BlockPos web = queue.poll();
			for (Direction side : Direction.values()) {
				BlockPos next = web.relative(side);
				if (tangle.contains(next) && !torn.contains(next) && standing.add(next)) queue.add(next);
			}
		}
		List<BlockPos> webs = new ArrayList<>(tangle);
		webs.removeAll(standing);
		return webs;
	}

	/** One leaf or log has gone, by whatever way: the webs it alone was holding go too. */
	public static void tearFrom(ServerLevel level, BlockPos gone) {
		for (BlockPos web : of(level, at -> false, List.of(gone))) level.destroyBlock(web, true);
	}

	private static void reach(ServerLevel level, BlockPos at, Set<BlockPos> tangle, ArrayDeque<BlockPos> queue) {
		for (Direction side : Direction.values()) {
			BlockPos next = at.relative(side);
			if (tangle.size() < MOST && web(level, next) && tangle.add(next)) queue.add(next);
		}
	}

	private static boolean leadsOut(ServerLevel level, BlockPos web, Set<BlockPos> tangle) {
		for (Direction side : Direction.values()) {
			BlockPos next = web.relative(side);
			if (!tangle.contains(next) && web(level, next)) return true;
		}
		return false;
	}

	/** The sides of a web still held once all that has gone, by Better Webs' own rule; a place not loaded holds. */
	private static int held(ServerLevel level, BlockPos web, Predicate<BlockPos> going, Set<BlockPos> torn, boolean byWebs) {
		int held = 0;
		for (Direction side : Direction.values()) {
			BlockPos at = web.relative(side);
			if (going.test(at) || torn.contains(at)) continue;
			if (!level.hasChunkAt(at)) {
				held++;
				continue;
			}
			BlockState beyond = level.getBlockState(at);
			if (beyond.is(Blocks.COBWEB) ? byWebs : beyond.isFaceSturdy(level, at, side.getOpposite(), SupportType.CENTER)
					|| !beyond.getCollisionShape(level, at).isEmpty()) held++;
		}
		return held;
	}

	private static boolean web(ServerLevel level, BlockPos at) {
		return level.hasChunkAt(at) && level.getBlockState(at).is(Blocks.COBWEB);
	}
}
