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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;

/**
 * A web against the trunk does not keep a tree standing, and the webs strung to it come down with it,
 * out through the webs strung to those, giving string; a web a wall and a floor still hold stays. The
 * webs of a crown whose leaves fall by themselves go with the leaves.
 */
public final class WebsComeDown implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			BlockPos felled = home.get().offset(10, 0, 0), rotted = home.get().offset(10, 0, 24);
			List<BlockPos> webs = new ArrayList<>(), left = new ArrayList<>();
			BlockPos kept = felled.west();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				var source = server.createCommandSourceStack().withSuppressedOutput();
				for (BlockPos at : List.of(felled, rotted)) server.getCommands().performPrefixedCommand(source,
					"place feature minecraft:birch %d %d %d".formatted(at.getX(), at.getY(), at.getZ()));
				server.getCommands().performPrefixedCommand(source, "gamerule spawn_mobs false");
				session.player().setGameMode(GameType.SURVIVAL);
				// Against the trunk two up, and another strung only to it; one off the crown's side, and a square of four beyond it.
				web(level, webs, felled.above(1).north());
				web(level, webs, felled.above(1).north(2));
				BlockPos edge = offCrown(level, felled);
				web(level, webs, edge);
				for (BlockPos at : List.of(edge.east(), edge.east(2), edge.east().above(), edge.east(2).above())) web(level, webs, at);
				// Held by the ground and a wall besides the trunk.
				level.setBlockAndUpdate(kept.north(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(kept, Blocks.COBWEB.defaultBlockState());
				web(level, left, offCrown(level, rotted));
			});
			session.waitTicks(10);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				if (!session.player().gameMode.destroyBlock(felled)) throw new AssertionError("the birch's foot would not break");
				if (level.getBlockState(felled.above()).is(BlockTags.LOGS)) throw new AssertionError("a web on its trunk kept the birch standing");
				if (Felling.falling() != 1) throw new AssertionError("the birch is not falling");
			});
			session.waitTicks(80);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (BlockPos web : webs) if (level.getBlockState(web).is(Blocks.COBWEB)) throw new AssertionError("a web hangs at " + web + ", tree at " + felled);
				if (!level.getBlockState(kept).is(Blocks.COBWEB)) throw new AssertionError("the web a wall and the ground hold went with the tree");
				int string = 0;
				for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(felled).inflate(16))) if (item.getItem().is(Items.STRING)) string += item.getItem().getCount();
				if (string != webs.size()) throw new AssertionError(webs.size() + " webs came down and gave " + string + " string");
				for (BlockPos at = rotted; level.getBlockState(at).is(BlockTags.LOGS); at = at.above()) level.removeBlock(at, false);
			});
			session.waitTicks(120);
			session.onServer(server -> {
				for (BlockPos web : left) if (server.overworld().getBlockState(web).is(Blocks.COBWEB)) throw new AssertionError("the crown rotted and left a web at " + web);
			});
			System.out.println("[better-trees test] PASSED WebsComeDown");
		});
	}

	private static void web(ServerLevel level, List<BlockPos> webs, BlockPos at) {
		if (!level.getBlockState(at).isAir()) throw new AssertionError("no room for a web at " + at + ", but " + level.getBlockState(at) + ": the scene is wrong");
		level.setBlockAndUpdate(at, Blocks.COBWEB.defaultBlockState());
		webs.add(at);
	}

	/** The first open place east of the crown, against a leaf of it, with room for more webs beyond. */
	private static BlockPos offCrown(ServerLevel level, BlockPos foot) {
		for (int up = 8; up > 1; up--) {
			BlockPos last = null;
			for (int out = 1; out < 5; out++) if (level.getBlockState(foot.above(up).east(out)).getBlock() instanceof LeavesBlock) last = foot.above(up).east(out + 1);
			if (last != null && level.getBlockState(last).isAir() && level.getBlockState(last.relative(Direction.UP)).isAir()) return last;
		}
		throw new AssertionError("the birch at " + foot + " grew no crown: the scene is wrong");
	}
}
