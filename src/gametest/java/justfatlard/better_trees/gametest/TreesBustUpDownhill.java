package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A tree felled down a hill busts up where it hits: nothing of it lies further down than two blocks below
 * its foot, and every log of the rest is in one heap. A thin trunk and a thick one alike. One cut three
 * logs up on level ground still lies whole, however far that is to come down.
 */
public final class TreesBustUpDownhill implements FabricClientGameTest {
	private static final int TALL = 12;
	private static final int REACH = 20;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> {
				home.set(session.player().blockPosition().above(30));
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamemode survival @a");
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule spawn_mobs false");
			});
			BlockPos thin = home.get().offset(6, 0, -24);
			BlockPos thick = home.get().offset(6, 0, 0);
			BlockPos high = home.get().offset(6, 0, 24);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				grow(level, thin, 1, true);
				grow(level, thick, 2, true);
				grow(level, high, 1, false);
			});
			session.waitTicks(20);
			List<String> wrong = new ArrayList<>();
			for (BlockPos foot : List.of(thin, thick, high)) {
				int wide = foot.equals(thick) ? 2 : 1;
				int up = foot.equals(high) ? 3 : 0;
				Set<UUID> byHand = new HashSet<>();
				int[] grown = new int[1];
				session.onServer(server -> {
					loose(server.overworld()).forEach(ItemEntity::discard);
					session.player().getInventory().clearContent();
					grown[0] = standing(server.overworld(), foot);
					check(grown[0] == TALL * wide * wide, "the tree at " + foot + " has " + grown[0] + " logs");
					session.player().teleportTo(foot.getX() - 1.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) {
						BlockPos log = foot.offset(x, up, z);
						check(session.player().gameMode.destroyBlock(log), "the log at " + log + " would not break");
					}
					check(Felling.falling() == 1, "the tree at " + foot + " did not fall");
					byHand.clear();
					loose(server.overworld()).forEach(item -> byHand.add(item.getUUID()));
				});
				for (int waited = 0; waited < 30; waited++) {
					session.waitTicks(5);
					boolean[] down = new boolean[1];
					session.onServer(server -> down[0] = Felling.falling() == 0);
					if (down[0]) break;
				}
				// Turned to look down the slope at what became of it.
				session.onServer(server -> session.player().teleportTo(server.overworld(), foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5, Set.of(), -90, 25, true));
				session.waitTicks(5);
				context.takeScreenshot("felled-" + (foot.equals(thin) ? "thin-downhill" : foot.equals(thick) ? "thick-downhill" : "cut-high"));
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					check(Felling.falling() == 0, "the tree at " + foot + " never landed");
					int lying = 0;
					int low = 0;
					for (BlockPos at : BlockPos.betweenClosed(foot.offset(wide, -REACH - 2, -5), foot.offset(REACH + 2, 6, 6))) {
						boolean log = level.getBlockState(at).is(BlockTags.LOGS);
						if (log) lying++;
						if ((log || level.getBlockState(at).getBlock() instanceof LeavesBlock) && at.getY() < foot.getY() - 2) low++;
					}
					// Every log there was, once: standing, lying, loose wherever it rolled, or picked up; the one cut by hand with the rest.
					int blocks = standing(level, foot);
					int items = loose(level).stream().mapToInt(item -> item.getItem().getCount()).sum();
					int held = session.player().getInventory().countItem(wide > 1 ? Items.DARK_OAK_LOG : Items.BIRCH_LOG);
					System.out.println("[better-trees test] LOGS at " + foot + ": " + grown[0] + " grew, " + blocks + " in place, " + items + " loose, " + held + " picked up");
					if (blocks + items + held != grown[0]) wrong.add(foot + ": " + grown[0] + " logs grew, and " + blocks + " in place, " + items + " loose and " + held + " picked up came of them, loose at "
						+ loose(level).stream().map(item -> item.getItem().getCount() + (byHand.contains(item.getUUID()) ? " by hand " : " ") + item.position().subtract(Vec3.atBottomCenterOf(foot))).toList());
					int above = (TALL - 1 - up) * wide * wide;
					if (foot.equals(high)) {
						if (lying != above) wrong.add("cut high on level ground, " + lying + " of " + above + " logs lie");
						return;
					}
					List<ItemEntity> loose = level.getEntitiesOfClass(ItemEntity.class, new AABB(foot).expandTowards(REACH, -REACH - 2, 0).inflate(5),
						item -> item.getItem().is(ItemTags.LOGS) && !byHand.contains(item.getUUID()));
					if (low > 0) wrong.add(foot + ": " + low + " of its blocks lie down the slope");
					if (lying < 1 || lying > 4 * wide * wide) wrong.add(foot + ": " + lying + " logs lie at the top");
					double least = loose.stream().mapToDouble(ItemEntity::getX).min().orElse(0);
					double most = loose.stream().mapToDouble(ItemEntity::getX).max().orElse(0);
					if (most - least > 4) wrong.add(foot + ": its logs are strewn over " + (most - least) + " blocks");
				});
			}
			check(wrong.isEmpty(), String.join("; ", wrong));
		});
		System.out.println("[better-trees test] PASSED TreesBustUpDownhill");
	}

	private static List<ItemEntity> loose(ServerLevel level) {
		List<ItemEntity> found = new ArrayList<>();
		for (Entity entity : level.getAllEntities()) if (entity instanceof ItemEntity item && item.isAlive() && item.getItem().is(ItemTags.LOGS)) found.add(item);
		return found;
	}

	/** The logs in place at this tree, as it grew or as it lies. */
	private static int standing(ServerLevel level, BlockPos foot) {
		int logs = 0;
		for (BlockPos at : BlockPos.betweenClosed(foot.offset(-REACH, -REACH - 4, -11), foot.offset(REACH + 4, TALL + 4, 12))) if (level.getBlockState(at).is(BlockTags.LOGS)) logs++;
		return logs;
	}

	/** A trunk this wide with leaves over it, on ground that goes down a block for each block out, or stays level. */
	private static void grow(ServerLevel level, BlockPos foot, int wide, boolean hill) {
		for (int out = -4; out <= REACH; out++) for (int side = -6; side <= 7; side++) {
			int down = hill ? Math.max(0, out - wide + 1) : 0;
			for (int under = 1; under <= 2; under++) level.setBlock(foot.offset(out, -down - under, side), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		for (int up = 0; up < TALL; up++) for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) {
			level.setBlockAndUpdate(foot.offset(x, up, z), (wide > 1 ? Blocks.DARK_OAK_LOG : Blocks.BIRCH_LOG).defaultBlockState());
		}
		for (int up = TALL - 3; up <= TALL; up++) for (int x = -2; x < wide + 2; x++) for (int z = -2; z < wide + 2; z++) {
			BlockPos at = foot.offset(x, up, z);
			if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at,
				(wide > 1 ? Blocks.DARK_OAK_LEAVES : Blocks.BIRCH_LEAVES).defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
