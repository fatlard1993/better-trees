package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.entity.state.BlockDisplayEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A falling tree's leaves are drawn in the colour they had standing. The fall is drawn with block
 * displays, and a display's block was coloured as if it stood nowhere: an oak's leaves, which take
 * the biome's foliage colour, fell in the plain default green and turned the swamp's colour only as
 * they landed. Each falling leaf is drawn as the standing leaf at that place was; a birch and a
 * spruce keep their own fixed colours, and a cherry, which no biome colours, stays untinted.
 */
public final class FallingLeavesKeepTheirColour implements FabricClientGameTest {
	private record Kind(String feature, Block log, Block leaves) {}

	private static final List<Kind> KINDS = List.of(
		new Kind("minecraft:oak", Blocks.OAK_LOG, Blocks.OAK_LEAVES),
		new Kind("minecraft:birch", Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES),
		new Kind("minecraft:spruce", Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
		new Kind("minecraft:cherry", Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES));

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");

			for (int i = 0; i < KINDS.size(); i++) {
				Kind kind = KINDS.get(i);
				BlockPos foot = home.get().offset(10, 0, 24 * i);
				// A swamp all round the tree and well past its crown, so the blended colour is the swamp's alone.
				console(session, "fillbiome %d %d %d %d %d %d minecraft:swamp".formatted(foot.getX() - 10, foot.getY() - 2,
					foot.getZ() - 10, foot.getX() + 10, foot.getY() + 28, foot.getZ() + 10));
				console(session, "place feature %s %d %d %d".formatted(kind.feature(), foot.getX(), foot.getY(), foot.getZ()));
				session.waitTicks(20);
				session.onServer(server -> check(server.overworld().getBlockState(foot).is(kind.log()),
					"no " + kind.feature() + " grew at " + foot));

				// The swamp must colour an oak's leaves away from the plain default, or the test shows nothing.
				if (kind.leaves() == Blocks.OAK_LEAVES) {
					BlockState leaf = kind.leaves().defaultBlockState();
					int standing = context.computeOnClient(client ->
						client.getBlockColors().getTintSource(leaf, 0).colorInWorld(leaf, client.level, foot.above(3)));
					int plain = context.computeOnClient(client -> client.getBlockColors().getTintSource(leaf, 0).color(leaf));
					check(standing != plain, "the standing oak in the swamp is drawn in the plain colour " + hex(plain)
						+ ": the biome did not take, so the test shows nothing");
				}

				session.onServer(server -> {
					session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(foot), "the " + kind.feature() + "'s foot at " + foot + " would not break");
					check(Felling.falling() == 1, "the " + kind.feature() + " at " + foot + " did not fall");
				});
				// Long enough for the displays to reach the client, well short of the landing.
				session.waitTicks(4);

				String wrong = context.computeOnClient(client -> {
					int leaves = 0;
					StringBuilder off = new StringBuilder();
					for (Entity entity : client.level.entitiesForRendering()) {
						if (!(entity instanceof Display.BlockDisplay display)) continue;
						BlockState state = display.blockRenderState() == null ? null : display.blockRenderState().blockState();
						if (state == null || !state.is(kind.leaves())) continue;
						if (display.blockPosition().distManhattan(foot) > 24) continue;
						leaves++;
						int[] drawn = drawnTints(client, display);
						int[] standing = standingTints(client, state, display.blockPosition());
						if (!Arrays.equals(drawn, standing)) {
							if (off.length() < 400) off.append("\n  the leaf at ").append(display.blockPosition())
								.append(" falls tinted ").append(hex(drawn)).append(", standing it was ").append(hex(standing));
						}
					}
					if (leaves == 0) return "no falling " + kind.leaves() + " reached the client";
					return off.isEmpty() ? null : off.toString();
				});
				check(wrong == null, "the falling " + kind.feature() + "'s leaves are not drawn in their standing colour:" + wrong);

				session.waitTicks(80);
				session.onServer(server -> check(Felling.falling() == 0, "the " + kind.feature() + " at " + foot + " never landed"));
			}
		});
	}

	/** The tints the game resolves to draw this display's block, as its renderer extracts them for a frame. */
	private static int[] drawnTints(Minecraft client, Display.BlockDisplay display) {
		var state = (BlockDisplayEntityRenderState) client.getEntityRenderDispatcher().extractEntity(display, 1F);
		return state.blockModel.tintLayers().toIntArray();
	}

	/** The tints the world draws this block with standing at this place. */
	private static int[] standingTints(Minecraft client, BlockState state, BlockPos pos) {
		List<BlockTintSource> sources = client.getBlockColors().getTintSources(state);
		int[] tints = new int[sources.size()];
		for (int i = 0; i < tints.length; i++) tints[i] = sources.get(i).colorInWorld(state, client.level, pos);
		return tints;
	}

	private static String hex(int colour) {
		return "#%06X".formatted(colour & 0xFFFFFF);
	}

	private static String hex(int[] colours) {
		List<String> out = new ArrayList<>();
		for (int colour : colours) out.add(hex(colour));
		return out.toString();
	}

	/** An operator's command: the player in a test world is not one. */
	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
