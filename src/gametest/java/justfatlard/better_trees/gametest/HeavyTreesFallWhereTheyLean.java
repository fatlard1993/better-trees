package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

/** Cut from the west, an even tree and one a little heavy to the south fall east; one far heavier to the south falls south. */
public final class HeavyTreesFallWhereTheyLean implements FabricClientGameTest {
	private static final int TALL = 7;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			List<String> wrong = new ArrayList<>();
			int[] limbs = {0, 1, 6};
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				session.player().setGameMode(GameType.SURVIVAL);
				for (int i = 0; i < limbs.length; i++) {
					BlockPos foot = foot(home.get(), i);
					for (int up = 0; up < TALL; up++) level.setBlockAndUpdate(foot.above(up), Blocks.OAK_LOG.defaultBlockState());
					for (int out = 1; out <= limbs[i]; out++) level.setBlockAndUpdate(foot.offset(0, TALL - 2, out), Blocks.OAK_LOG.defaultBlockState());
					for (int x = -1; x <= 1; x++) for (int z = -1; z <= limbs[i] + 1; z++) for (int up = TALL - 3; up <= TALL; up++) {
						BlockPos at = foot.offset(x, up, z);
						if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
					}
					session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(foot), "the foot at " + foot + " would not break");
					check(Felling.falling() == i + 1, "the tree with a limb of " + limbs[i] + " is not falling");
				}
			});
			session.waitTicks(80);
			session.onServer(server -> {
				check(Felling.falling() == 0, "a tree never landed");
				for (int i = 0; i < limbs.length; i++) {
					Direction way = i == 2 ? Direction.SOUTH : Direction.EAST;
					if (!server.overworld().getBlockState(foot(home.get(), i).relative(way)).is(Blocks.OAK_LOG)) wrong.add("the tree with a limb of " + limbs[i] + " to the south did not fall " + way);
				}
			});
			check(wrong.isEmpty(), String.join("; ", wrong));
			System.out.println("[better-trees test] PASSED HeavyTreesFallWhereTheyLean");
		});
	}

	private static BlockPos foot(BlockPos home, int tree) {
		return home.offset(12, 0, tree * 24);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
