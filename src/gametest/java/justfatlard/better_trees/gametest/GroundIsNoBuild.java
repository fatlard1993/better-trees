package justfatlard.better_trees.gametest;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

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

/**
 * The ground a tree grows in and what grows beside it are no build. A birch with a grassy bank
 * against its trunk, as on any hillside, falls; so do ones with a flower, a sapling or a mushroom at
 * their foot, and ones against sand, snow or podzol. A stone against the trunk is as often a wall as a
 * cliff, and that one still stands to be chopped by hand.
 */
public final class GroundIsNoBuild implements FabricClientGameTest {
	private record Case(String what, boolean falls, BiConsumer<ServerLevel, BlockPos> beside) {}

	private static final List<Case> CASES = List.of(
		new Case("a grassy bank against its trunk", true, (level, foot) -> {
			level.setBlockAndUpdate(foot.above().north(), Blocks.GRASS_BLOCK.defaultBlockState());
			level.setBlockAndUpdate(foot.above().south(), Blocks.GRASS_BLOCK.defaultBlockState());
		}),
		new Case("a poppy at its foot", true, (level, foot) -> level.setBlockAndUpdate(foot.north(), Blocks.POPPY.defaultBlockState())),
		new Case("a sapling at its foot", true, (level, foot) -> level.setBlockAndUpdate(foot.north(), Blocks.BIRCH_SAPLING.defaultBlockState())),
		new Case("a brown mushroom at its foot", true, (level, foot) -> level.setBlockAndUpdate(foot.north(), Blocks.BROWN_MUSHROOM.defaultBlockState())),
		new Case("sand against its trunk", true, (level, foot) -> level.setBlockAndUpdate(foot.above().north(), Blocks.SAND.defaultBlockState())),
		new Case("snow against its trunk", true, (level, foot) -> level.setBlockAndUpdate(foot.above().north(), Blocks.SNOW_BLOCK.defaultBlockState())),
		new Case("podzol against its trunk", true, (level, foot) -> level.setBlockAndUpdate(foot.above().north(), Blocks.PODZOL.defaultBlockState())),
		new Case("a stone against its trunk", false, (level, foot) -> level.setBlockAndUpdate(foot.above().north(), Blocks.STONE.defaultBlockState())));

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			for (int i = 0; i < CASES.size(); i++) {
				Case c = CASES.get(i);
				BlockPos foot = home.get().offset(10, 0, 16 * (i - CASES.size() / 2));
				console(session, "place feature minecraft:birch %d %d %d".formatted(foot.getX(), foot.getY(), foot.getZ()));
				session.waitTicks(20);
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					check(level.getBlockState(foot.above(2)).is(Blocks.BIRCH_LOG), "no birch grew at " + foot);
					c.beside().accept(level, foot);
					session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(foot), "the birch's foot at " + foot + " would not break");
					boolean fell = Felling.falling() == 1 || !level.getBlockState(foot.above()).is(Blocks.BIRCH_LOG);
					check(fell == c.falls(), "the birch with " + c.what() + (c.falls() ? " did not fall" : " fell"));
				});
				session.waitTicks(60);
			}
		});
	}

	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
