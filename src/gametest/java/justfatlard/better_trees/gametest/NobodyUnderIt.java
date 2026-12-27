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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** With falling trees set to do no harm, a birch is felled into a crowd standing all round it: none is left in a log or a leaf, and none is sent far. */
public final class NobodyUnderIt implements FabricClientGameTest {
	private static final int OUT = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			BlockPos foot = home.get().offset(12, 0, 0);
			List<Villager> crowd = new ArrayList<>();
			List<Vec3> stood = new ArrayList<>();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				session.player().setGameMode(GameType.SURVIVAL);
				hurts(server, false);
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
					"place feature minecraft:birch %d %d %d".formatted(foot.getX(), foot.getY(), foot.getZ()));
				for (Direction way : Direction.Plane.HORIZONTAL) for (int out = 1; out <= OUT; out++) {
					Villager one = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
					one.setNoAi(true);
					BlockPos at = foot.relative(way, out);
					one.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
					level.addFreshEntity(one);
					crowd.add(one);
					stood.add(one.position());
				}
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				if (!session.player().gameMode.destroyBlock(foot)) throw new AssertionError("the birch's foot would not break");
				if (Felling.falling() != 1) throw new AssertionError("the birch is not falling");
			});
			session.waitTicks(80);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				int under = 0;
				for (int i = 0; i < crowd.size(); i++) {
					Villager one = crowd.get(i);
					Vec3 was = stood.get(i);
					if (!level.noBlockCollision(one, one.getBoundingBox().move(was.subtract(one.position())).deflate(0.01))) under++;
					if (!level.noBlockCollision(one, one.getBoundingBox().deflate(0.01))) throw new AssertionError("the birch came down on one who stood at " + was + " and they are in it");
					if (one.position().distanceTo(was) > 6) throw new AssertionError("one who stood at " + was + " was sent to " + one.position());
				}
				if (under == 0) throw new AssertionError("the birch fell on nobody: the scene is wrong");
				for (Villager one : crowd) one.discard();
				hurts(server, true);
			});
			System.out.println("[better-trees test] PASSED NobodyUnderIt");
		});
	}

	static void hurts(MinecraftServer server, boolean so) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
			"pandorical settings better-trees-justfatlard fallingHurts " + so);
	}
}
