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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;

/**
 * A trunk hurts whoever it comes down on, harder further up the tree, leaves whoever lives under it to
 * suffocate, and does nothing to anyone beside it.
 */
public final class TreesFallOnPeople implements FabricClientGameTest {
	private static final int TALL = 14;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			BlockPos foot = home.get().offset(12, 0, 0);
			List<Villager> crowd = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				session.player().setGameMode(GameType.SURVIVAL);
				for (int up = 0; up < TALL; up++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
					level.setBlockAndUpdate(foot.offset(x, up, z), Blocks.SPRUCE_LOG.defaultBlockState());
				}
				for (int up = TALL - 2; up <= TALL; up++) for (int x = -2; x <= 3; x++) for (int z = -2; z <= 3; z++) {
					BlockPos at = foot.offset(x, up, z);
					if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
				}
				// Near the foot, near the top, and beside where it lands.
				for (BlockPos at : List.of(foot.offset(5, 0, 0), foot.offset(TALL, 0, 0), foot.offset(5, 0, 3))) {
					Villager one = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
					one.setNoAi(true);
					one.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
					level.addFreshEntity(one);
					crowd.add(one);
				}
				session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				for (BlockPos log : List.of(foot.south(), foot.east().south(), foot.east(), foot)) {
					check(session.player().gameMode.destroyBlock(log), "the log at " + log + " would not break");
				}
				check(Felling.falling() == 1, "the tree is not falling");
			});
			Villager low = crowd.get(0);
			Villager high = crowd.get(1);
			Villager beside = crowd.get(2);
			float[] left = new float[1];
			Vec3[] where = new Vec3[1];
			for (int waited = 0; waited < 100; waited++) {
				session.waitTicks(1);
				boolean[] landed = new boolean[1];
				session.onServer(server -> landed[0] = Felling.falling() == 0);
				if (landed[0]) break;
			}
			session.onServer(server -> {
				check(Felling.falling() == 0, "the tree never landed");
				left[0] = low.getHealth();
				where[0] = low.position();
				check(low.isAlive() && left[0] < low.getMaxHealth(), "one under the foot of the trunk has " + left[0] + " health left");
				check(!high.isAlive(), "one under the top of a tree " + TALL + " high lives, with " + high.getHealth());
				check(high.getLastDamageSource() == null || high.getLastDamageSource().getEntity() == session.player(), "nobody is held to have done it");
				check(beside.getHealth() == beside.getMaxHealth(), "one beside the trunk has " + beside.getHealth() + " health left");
				check(low.position().distanceTo(new Vec3(foot.getX() + 5.5, foot.getY(), foot.getZ() + 0.5)) < 0.5, "one under the trunk was moved to " + where[0]);
			});
			session.waitTicks(60);
			session.onServer(server -> {
				check(low.getHealth() < left[0], "one buried in the trunk does not suffocate: " + low.getHealth() + " health left of " + left[0]);
				for (Villager one : crowd) one.discard();
			});
			System.out.println("[better-trees test] PASSED TreesFallOnPeople");
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
