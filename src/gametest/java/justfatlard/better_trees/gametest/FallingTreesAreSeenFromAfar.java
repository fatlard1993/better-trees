package justfatlard.better_trees.gametest;

import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * A tree falls where anybody within 96 blocks can see it, so that is how far off a client draws its
 * pieces. A client draws a display only so far from where it stands, 64 blocks unless told otherwise,
 * so from further off than that the tree vanished as it was cut, and from nearer the pieces carried
 * furthest away went missing as it fell.
 */
public final class FallingTreesAreSeenFromAfar implements FabricClientGameTest {
	/** Further than a display is drawn by default, and inside the 96 blocks a fall is drawn for at all. */
	private static final double LOOKING_FROM = 90;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
				"gamemode survival @a"));
			BlockPos foot = home.get().offset(10, 0, 0);
			session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
				"place feature minecraft:birch %d %d %d".formatted(foot.getX(), foot.getY(), foot.getZ())));
			session.waitTicks(20);
			session.onServer(server -> {
				session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(foot), "the birch's foot at " + foot + " would not break");
				check(Felling.falling() == 1, "the birch at " + foot + " did not fall");
			});
			// Long enough for the drawing to reach the client, well short of the landing.
			session.waitTicks(3);
			String unseen = context.computeOnClient(client -> {
				int pieces = 0;
				for (Entity entity : client.level.getEntities((Entity) null, new AABB(foot).inflate(8, 20, 8),
						entity -> entity instanceof Display.BlockDisplay)) {
					pieces++;
					if (!entity.shouldRenderAtSqrDistance(LOOKING_FROM * LOOKING_FROM)) {
						return "the piece at " + entity.blockPosition() + " is not drawn from " + LOOKING_FROM + " blocks off";
					}
				}
				return pieces == 0 ? "no piece of the falling birch reached the client" : null;
			});
			check(unseen == null, String.valueOf(unseen));
			session.waitTicks(60);
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
