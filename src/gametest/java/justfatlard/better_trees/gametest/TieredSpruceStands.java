package justfatlard.better_trees.gametest;

import justfatlard.better_trees.AncientTrees;
import justfatlard.better_trees.LeafStairsBlock;
import justfatlard.better_trees.LeafStairsProcessor;
import justfatlard.better_trees.TieredSpruce;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The tiered ancient spruce, grown from an ordinary one by the path worldgen takes: four logs of
 * trunk bare at the foot, skirts that flare wider than the layers above them, a single leaf at the tip,
 * and every leaf near enough to a log that none of it decays.
 */
public final class TieredSpruceStands implements FabricClientGameTest {
	private static final int REACH = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full() && !Pictures.wanted()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 1000");
			server.runCommand("gamemode spectator @a");

			BlockPos at = server.computeOnServer(s -> connection.getServerPlayer().blockPosition()).offset(0, 0, -30);
			server.runCommand("place feature minecraft:spruce %d %d %d".formatted(at.getX(), at.getY(), at.getZ()));
			context.waitTicks(20);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				check(level.getBlockState(at).is(Blocks.SPRUCE_LOG), "no spruce stood at " + at + " to grow from");
				long seed = seedFor(AncientTrees.SpruceForm.TIERED);
				RandomSource random = RandomSource.create(seed);
				check(LeafStairsProcessor.placeAncientExtension(level, level.getChunkSource().getGenerator(), at, random),
					"the spruce did not go ancient");

				for (int y = 0; y < TieredSpruce.FOOT; y++) {
					check(count(level, at, y, true) == 4 && trunkAt(level, at.above(y)), "the trunk is not four logs at " + y + " up");
					check(count(level, at, y, false) == 0, "leaves on the bare foot, " + y + " up");
				}
				int tip = top(level, at);
				check(count(level, at, tip, false) == 1, "the tip is not one leaf");
				check(tip >= 27, "only " + tip + " blocks to the tip");
				check(count(level, at, tip - 3, true) == 4, "more than two layers of leaves between the trunk and the tip");
				check(count(level, at, tip - 2, true) == 0 && count(level, at, tip - 1, true) == 0, "bare trunk right under the tip");
				int skirts = 0;
				for (int y = TieredSpruce.FOOT; y < tip - 8; y += 3) {
					int skirt = count(level, at, y, false), above = count(level, at, y + 1, false), drawnIn = count(level, at, y + 2, false);
					check(skirt > above && skirt > drawnIn, "no skirt " + y + " up: " + skirt + ", " + above + ", " + drawnIn);
					skirts++;
				}
				check(skirts >= 5, "only " + skirts + " skirts");
				LeafStairsProcessor.process(level, at, random, true);
			});

			// Long enough, at this rate, for a leaf too far from its log to learn it and go.
			int grown = server.computeOnServer(s -> foliage(s.overworld(), at));
			server.runCommand("gamerule random_tick_speed 2000");
			context.waitTicks(100);
			server.runCommand("gamerule random_tick_speed 3");
			int kept = server.computeOnServer(s -> foliage(s.overworld(), at));
			check(grown > 500, "the crown is only " + grown + " leaves");
			check(kept == grown, (grown - kept) + " of its " + grown + " leaves decayed");

			if (!Pictures.wanted()) return;
			server.runCommand("tp @a %.1f %d %.1f 180 0".formatted(at.getX() + 1.0, at.getY() + 14, at.getZ() + 32.0));
			context.waitTicks(80);
			context.takeScreenshot(TestScreenshotOptions.of("ancient-tiered-spruce").withSize(1920, 1080).disableCounterPrefix());
		}
	}

	private static long seedFor(AncientTrees.SpruceForm form) {
		for (long seed = 1; seed < 1000; seed++) {
			if (AncientTrees.SpruceForm.roll(RandomSource.create(seed)) == form) return seed;
		}
		throw new AssertionError("no seed in a thousand rolls a " + form + " spruce");
	}

	private static boolean trunkAt(ServerLevel level, BlockPos corner) {
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
			if (!level.getBlockState(pos).is(Blocks.SPRUCE_LOG)) return false;
		}
		return true;
	}

	private static int count(ServerLevel level, BlockPos at, int up, boolean logs) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-REACH, up, -REACH), at.offset(REACH, up, REACH))) {
			BlockState state = level.getBlockState(pos);
			if (logs ? state.is(BlockTags.LOGS) : isFoliage(state)) found++;
		}
		return found;
	}

	private static int top(ServerLevel level, BlockPos at) {
		for (int up = 60; up > 0; up--) if (count(level, at, up, false) > 0) return up;
		throw new AssertionError("no leaves at all");
	}

	private static int foliage(ServerLevel level, BlockPos at) {
		int found = 0;
		for (int up = 0; up <= 60; up++) found += count(level, at, up, false);
		return found;
	}

	private static boolean isFoliage(BlockState state) {
		return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeafStairsBlock;
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
