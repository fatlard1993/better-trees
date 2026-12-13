package justfatlard.better_trees.gametest;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.better_trees.felling.Tree;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A tree falling is drawn with everything the standing tree showed. Leaves are see-through, so the
 * trunk is seen through the crown, and the leaves just under the crown's surface are seen through
 * the ones on it: each needs its piece in the drawing, or the trunk goes missing in the middle as
 * the tree comes down and the crown turns hollow. A block the world draws no face of is the deep
 * middle of a crown: a leaf walled in by leaves on every side, whose every neighbour is walled in
 * too, which is what Pandorical's leaf culling (asked for by this mod) leaves undrawn.
 */
public final class FallingTreesAreDrawnWhole implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			BlockPos[] feet = {home.get().offset(10, 0, 0), home.get().offset(10, 0, 20)};
			console(session, "place feature minecraft:birch %d %d %d".formatted(feet[0].getX(), feet[0].getY(), feet[0].getZ()));
			console(session, "place feature minecraft:oak %d %d %d".formatted(feet[1].getX(), feet[1].getY(), feet[1].getZ()));
			session.waitTicks(20);

			for (BlockPos foot : feet) {
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					BlockState cutState = level.getBlockState(foot);
					Tree.Found found = Tree.find(level, foot, cutState, 256);
					check(found.tree() != null, "no tree grew at " + foot + ": " + found.refusal());
					Map<BlockPos, BlockState> tree = new HashMap<>(found.tree().logs);
					tree.putAll(found.tree().leaves);

					// A trunk inside its crown: wood with nothing but the tree on every side, seen through the leaves.
					int inside = 0;
					for (BlockPos log : found.tree().logs.keySet()) if (enclosed(tree, foot, log)) inside++;
					check(inside > 0, "the tree at " + foot + " has no log inside its crown to look for");

					session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(foot), "the tree's foot at " + foot + " would not break");
					check(Felling.falling() == 1, "the tree at " + foot + " did not fall");

					Map<BlockPos, BlockState> drawn = new HashMap<>();
					for (Display.BlockDisplay display : level.getEntitiesOfClass(Display.BlockDisplay.class,
							new AABB(foot).inflate(8, 20, 8), display -> display.entityTags().contains(Felling.FALLING_TAG))) {
						drawn.put(display.blockPosition(), display.getBlockState());
					}
					for (Map.Entry<BlockPos, BlockState> log : found.tree().logs.entrySet()) {
						check(drawn.containsKey(log.getKey()), "the log at " + log.getKey() + " of the tree at " + foot
							+ " is not drawn falling" + (enclosed(tree, foot, log.getKey()) ? ", inside its crown" : ""));
					}
					int seen = 0;
					for (BlockPos leaf : found.tree().leaves.keySet()) {
						if (!seenInWorld(tree, foot, leaf)) continue;
						seen++;
						check(drawn.containsKey(leaf), "the leaf at " + leaf + " of the tree at " + foot
							+ ", which the standing tree shows, is not drawn falling");
					}
					check(seen > 0, "no leaf of the tree at " + foot + " is seen");
					for (Map.Entry<BlockPos, BlockState> piece : drawn.entrySet()) {
						check(piece.getValue() == tree.get(piece.getKey()), "the piece drawn at " + piece.getKey()
							+ " is " + piece.getValue() + ", where the tree had " + tree.get(piece.getKey()));
					}
				});
				session.waitTicks(80);
				session.onServer(server -> check(Felling.falling() == 0, "the tree at " + foot + " never landed"));
			}
		});
	}

	/** Nothing but the tree on any side; the cut is open. */
	private static boolean enclosed(Map<BlockPos, BlockState> tree, BlockPos cut, BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockPos next = pos.relative(side);
			if (next.equals(cut) || !tree.containsKey(next)) return false;
		}
		return true;
	}

	/**
	 * Whether the standing tree shows any face of this leaf, with its surroundings open: a face is
	 * hidden by wood against it, or by a leaf against it with leaves or wood on all six of its sides.
	 */
	private static boolean seenInWorld(Map<BlockPos, BlockState> tree, BlockPos cut, BlockPos leaf) {
		for (Direction side : Direction.values()) {
			BlockPos next = leaf.relative(side);
			BlockState there = next.equals(cut) ? null : tree.get(next);
			if (there == null) return true;
			if (there.getBlock() instanceof LeavesBlock && !enclosed(tree, cut, next)) return true;
		}
		return false;
	}

	/** An operator's command: the player in a test world is not one. */
	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
