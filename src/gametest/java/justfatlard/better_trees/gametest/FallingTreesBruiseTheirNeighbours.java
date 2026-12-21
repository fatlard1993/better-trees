package justfatlard.better_trees.gametest;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * A birch felled into an oak's crown breaks some of the oak's leaves on the way down, and none of its
 * logs; a hedge of placed leaves it falls through on its other side is left whole.
 */
public final class FallingTreesBruiseTheirNeighbours implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			BlockPos birch = home.get().offset(10, 0, 0);
			BlockPos oak = birch.east(5);
			console(session, "place feature minecraft:birch %d %d %d".formatted(birch.getX(), birch.getY(), birch.getZ()));
			console(session, "place feature minecraft:oak %d %d %d".formatted(oak.getX(), oak.getY(), oak.getZ()));
			session.waitTicks(20);

			AtomicInteger oakLeaves = new AtomicInteger();
			AtomicInteger oakLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(birch.above(3)).is(Blocks.BIRCH_LOG), "no birch grew at " + birch);
				check(level.getBlockState(oak.above(2)).is(Blocks.OAK_LOG), "no oak grew at " + oak);
				// A spruce hedge somebody planted against the birch's north side, where its crown sweeps down.
				for (int x = 1; x <= 4; x++) for (int y = 2; y <= 4; y++) {
					level.setBlock(birch.offset(x, y, -2), Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
						Block.UPDATE_ALL);
				}
				oakLeaves.set(count(level, oak, Blocks.OAK_LEAVES));
				oakLogs.set(count(level, oak, Blocks.OAK_LOG));
				check(oakLeaves.get() >= 10, "the oak at " + oak + " grew only " + oakLeaves.get() + " leaves");
				session.player().teleportTo(birch.getX() - 2.5, birch.getY(), birch.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(birch), "the birch's foot at " + birch + " would not break");
				check(Felling.falling() == 1, "the birch at " + birch + " did not fall");
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch never landed");
				int leaves = count(level, oak, Blocks.OAK_LEAVES);
				check(leaves < oakLeaves.get(), "the birch fell through the oak's crown and broke none of its " + oakLeaves.get() + " leaves");
				check(leaves > 0, "the birch stripped the oak bare");
				int logs = count(level, oak, Blocks.OAK_LOG);
				check(logs == oakLogs.get(), "the oak had " + oakLogs.get() + " logs and has " + logs + " after the birch fell on it");
				for (int x = 1; x <= 4; x++) for (int y = 2; y <= 4; y++) {
					BlockPos at = birch.offset(x, y, -2);
					check(level.getBlockState(at).is(Blocks.SPRUCE_LEAVES), "the birch broke the planted hedge at " + at);
				}
			});
		});
	}

	private static int count(ServerLevel level, BlockPos foot, Block block) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-4, 0, -4), foot.offset(4, 12, 4))) {
			if (level.getBlockState(pos).is(block)) found++;
		}
		return found;
	}

	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
