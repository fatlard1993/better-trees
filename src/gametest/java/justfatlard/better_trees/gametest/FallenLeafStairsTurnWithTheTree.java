package justfatlard.better_trees.gametest;

import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.Main;
import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;

/**
 * A leaf stair turns with the tree it falls with, and lies the way it was carried: the drawing
 * turns it, so a stair set down as it stood changes shape the moment the fall lands. A birch with a
 * stair stepping east on top of its trunk falls east; the turn carries the stair's slab to its
 * west side and its step down, which is a stair stepping west, at the end of the fallen trunk.
 */
public final class FallenLeafStairsTurnWithTheTree implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
				"gamemode survival @a"));
			BlockPos foot = home.get().offset(10, 0, 0);
			Block stairs = Main.LEAF_STAIRS_MAP.get(Blocks.BIRCH_LEAVES);
			BlockState stepEast = stairs.defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
				.setValue(BlockStateProperties.HALF, Half.BOTTOM)
				.setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.STRAIGHT)
				.setValue(LeavesBlock.DISTANCE, 1);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (int y = 0; y < 5; y++) level.setBlockAndUpdate(foot.above(y), Blocks.BIRCH_LOG.defaultBlockState());
				BlockState leaf = Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
				for (int y = 3; y < 5; y++) {
					for (Direction side : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(foot.above(y).relative(side), leaf);
				}
				level.setBlockAndUpdate(foot.above(5), stepEast);
			});
			session.waitTicks(5);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(foot.above(5)).is(stairs), "the leaf stair on the birch at " + foot + " is gone before the cut");
				session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(foot), "the birch's foot at " + foot + " would not break");
				check(Felling.falling() == 1, "the birch at " + foot + " did not fall");
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch at " + foot + " never landed");
				check(level.getBlockState(foot.east(4)).is(Blocks.BIRCH_LOG), "the birch's trunk does not reach "
					+ foot.east(4) + ": " + level.getBlockState(foot.east(4)));
				BlockState lying = level.getBlockState(foot.east(5));
				check(lying.is(stairs), "the leaf stair did not land at the end of the trunk, " + foot.east(5) + ": " + lying);
				check(lying.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.WEST
						&& lying.getValue(BlockStateProperties.HALF) == Half.BOTTOM
						&& lying.getValue(BlockStateProperties.STAIRS_SHAPE) == StairsShape.STRAIGHT,
					"the leaf stair stepping east on the standing birch lies as " + lying + ", not turned with the tree");
			});
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
