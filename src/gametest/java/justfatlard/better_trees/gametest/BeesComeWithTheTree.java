package justfatlard.better_trees.gametest;

import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * A birch with a bee nest on it falls, nest and all, rather than standing to be chopped by hand.
 * Felling it shakes the bees out of both its nests and sets every one on the player who swung. The
 * nest beside the trunk comes down with it and lies where the turn carries it, honey and all; the one
 * on the side it falls toward is driven into the ground, and crushed.
 */
public final class BeesComeWithTheTree implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			console(session, "gamerule spawn_mobs false");
			BlockPos foot = home.get().offset(10, 0, 0);
			console(session, "place feature minecraft:birch %d %d %d".formatted(foot.getX(), foot.getY(), foot.getZ()));
			session.waitTicks(20);

			// The player stands west, so it falls east: a nest on the trunk's north side lands north of
			// where the trunk lies; one on its east side is carried below the trunk's row.
			BlockPos beside = foot.above(3).north();
			BlockPos under = foot.above(2).east();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(foot.above(3)).is(Blocks.BIRCH_LOG), "no birch grew at " + foot + " tall enough for a nest");
				nest(level, beside, Direction.NORTH);
				nest(level, under, Direction.EAST);
				session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(foot), "the birch's foot at " + foot + " would not break");
				check(Felling.falling() == 1, "the birch at " + foot + " with bee nests on it did not fall");
				long angry = level.getEntitiesOfClass(Bee.class, new AABB(foot).inflate(12)).stream()
					.filter(bee -> bee.getTarget() == session.player()).count();
				check(angry == 4, "felling shook " + angry + " of the nests' 4 bees out at the player");
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch at " + foot + " never landed");
				BlockPos landed = foot.east(3).north();
				var there = level.getBlockState(landed);
				check(there.is(Blocks.BEE_NEST), "the nest beside the trunk did not land at " + landed + ": " + there);
				check(there.getValue(BeehiveBlock.HONEY_LEVEL) == 3, "the nest landed without its honey: " + there);
				int nests = 0;
				for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-4, -4, -6), foot.offset(16, 14, 6))) {
					if (level.getBlockState(pos).is(Blocks.BEE_NEST)) nests++;
				}
				check(nests == 1, "the nest the tree fell onto was not crushed: " + nests + " nests lie there");
			});
		});
	}

	/** A nest with honey in it and two bees home. */
	private static void nest(ServerLevel level, BlockPos at, Direction facing) {
		level.setBlockAndUpdate(at, Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.FACING, facing)
			.setValue(BeehiveBlock.HONEY_LEVEL, 3));
		check(level.getBlockEntity(at) instanceof BeehiveBlockEntity, "no nest at " + at);
		BeehiveBlockEntity hive = (BeehiveBlockEntity) level.getBlockEntity(at);
		for (int i = 0; i < 2; i++) {
			Bee bee = new Bee(EntityTypes.BEE, level);
			bee.setPos(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5);
			level.addFreshEntity(bee);
			hive.addOccupant(bee);
		}
		check(hive.getOccupantCount() == 2, "the nest at " + at + " holds " + hive.getOccupantCount() + " bees, not 2");
	}

	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
