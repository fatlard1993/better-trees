package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Saplings lying on grass beside a player stay saplings well past the minute a seed waits, however
 * long the player stays, as the ones a felled tree scatters must while its trunk is chopped up; once
 * the player has walked off, they take their chance.
 */
public final class SeedsWaitToBeLeft implements FabricClientGameTest {
	private static final int SEEDS = 20;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			List<ItemEntity> seeds = new ArrayList<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos plot = home.get().offset(4, 0, 0);
				for (int i = 0; i < SEEDS; i++) {
					BlockPos at = plot.offset(i % 5 * 2, 0, i / 5 * 2);
					level.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
					level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
					ItemEntity seed = new ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, new ItemStack(Items.OAK_SAPLING));
					seed.setDeltaMovement(0, 0, 0);
					seed.setUnlimitedLifetime();
					level.addFreshEntity(seed);
					seeds.add(seed);
				}
			});
			session.waitTicks(1400);
			session.onServer(server -> {
				long gone = seeds.stream().filter(ItemEntity::isRemoved).count();
				check(gone == 0, gone + " of " + SEEDS + " saplings took root beside the player");
				session.player().teleportTo(home.get().getX() - 48.5, home.get().getY(), home.get().getZ() + 0.5);
			});
			session.waitTicks(60);
			session.onServer(server -> {
				long gone = seeds.stream().filter(ItemEntity::isRemoved).count();
				check(gone > 0, "none of " + SEEDS + " saplings took root once the player had gone");
			});
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
