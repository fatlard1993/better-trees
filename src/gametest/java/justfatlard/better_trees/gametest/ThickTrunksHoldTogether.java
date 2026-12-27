package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/**
 * A trunk two logs thick comes down as one: over a dip it lies straight, all of it at one height, where
 * a single log would sink in; and where a stone is in its way it breaks right across, both sides of
 * the break lying whole.
 */
public final class ThickTrunksHoldTogether implements FabricClientGameTest {
	private static final int TALL = 12;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			session.onServer(server -> {
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamemode survival @a");
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule spawn_mobs false");
			});
			BlockPos dipped = home.get().offset(10, 0, 0);
			BlockPos stopped = home.get().offset(10, 0, 20);
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				grow(level, dipped);
				grow(level, stopped);
				// A dip three blocks long under one side of the first; a stone under one side of the second.
				for (int out = 6; out < 9; out++) level.setBlockAndUpdate(dipped.offset(out, -1, 0), Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(stopped.offset(7, 0, 0), Blocks.STONE.defaultBlockState());
				for (BlockPos foot : List.of(dipped, stopped)) fell(session, foot);
			});
			session.waitTicks(100);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "a tree never landed");
				for (int out = 2; out < TALL; out++) for (int up = 0; up < 2; up++) for (int side = 0; side < 2; side++) {
					if (!level.getBlockState(dipped.offset(out, up, side)).is(Blocks.DARK_OAK_LOG)) wrong.add("over the dip, no log lies at " + out + ", " + up + ", " + side);
					boolean lies = level.getBlockState(stopped.offset(out, up, side)).is(Blocks.DARK_OAK_LOG);
					if (lies == (out == 7)) wrong.add("against the stone, " + (lies ? "a log lies at " : "no log lies at ") + out + ", " + up + ", " + side);
				}
				check(level.getBlockState(stopped.offset(7, 0, 0)).is(Blocks.STONE), "the stone in the trunk's way is gone");
			});
			check(wrong.isEmpty(), wrong.size() + " wrong: " + String.join("; ", wrong));
		});
		System.out.println("[better-trees test] PASSED ThickTrunksHoldTogether");
	}

	/** Two logs by two and {@link #TALL} high, with leaves over it. */
	private static void grow(ServerLevel level, BlockPos foot) {
		for (int up = 0; up < TALL; up++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
			level.setBlockAndUpdate(foot.offset(x, up, z), Blocks.DARK_OAK_LOG.defaultBlockState());
		}
		for (int up = TALL - 3; up <= TALL; up++) for (int x = -2; x <= 3; x++) for (int z = -2; z <= 3; z++) {
			BlockPos at = foot.offset(x, up, z);
			if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
		}
	}

	/** Cut all four logs of the foot, from the west. */
	private static void fell(Smoke.Session session, BlockPos foot) {
		session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
		session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
		int before = Felling.falling();
		for (BlockPos log : List.of(foot.south(), foot.east().south(), foot.east(), foot)) {
			check(session.player().gameMode.destroyBlock(log), "the log at " + log + " would not break");
		}
		check(Felling.falling() == before + 1, "the thick tree at " + foot + " did not fall");
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
