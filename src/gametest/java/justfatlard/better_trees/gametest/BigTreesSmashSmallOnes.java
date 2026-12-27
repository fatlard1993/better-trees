package justfatlard.better_trees.gametest;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Crash;
import justfatlard.better_trees.felling.Creak;
import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;

/**
 * A giant spruce comes down across a small oak, a smaller one with somebody's plank on it, and a bed of
 * poppies: the first is smashed and dropped, the second stands, the poppies are crushed under the trunk.
 * A tree no bigger than its neighbour leaves it standing. The giant lands louder and deeper.
 */
public final class BigTreesSmashSmallOnes implements FabricClientGameTest {
	private static final int TALL = 20;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			BlockPos giant = home.get().offset(12, 0, 0);
			BlockPos small = giant.offset(8, 0, 0);
			BlockPos built = giant.offset(15, 0, 1);
			BlockPos even = home.get().offset(12, 0, 24);
			BlockPos neighbour = even.offset(4, 0, 0);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				session.player().setGameMode(GameType.SURVIVAL);
				tree(level, giant, TALL, 2, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
				tree(level, small, 5, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
				tree(level, built, 5, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
				level.setBlockAndUpdate(built.above().south(), Blocks.OAK_PLANKS.defaultBlockState());
				for (int out = 3; out <= 5; out++) for (int z = 0; z < 2; z++) level.setBlockAndUpdate(giant.offset(out, 0, z), Blocks.POPPY.defaultBlockState());
				tree(level, even, 7, 1, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
				tree(level, neighbour, 5, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
			});
			fell(session, even, 1);
			Crash quiet = Felling.lastCrash;
			Creak brief = Felling.lastCreak;
			session.onServer(server -> check(logs(server.overworld(), neighbour) == 5, "a birch brought down an oak of its own size"));
			fell(session, giant, 2);
			Crash loud = Felling.lastCrash;
			Creak drawnOut = Felling.lastCreak;
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(logs(level, small) == 0, logs(level, small) + " logs of the small oak still stand under the giant");
				check(level.getBlockState(small).is(Blocks.SPRUCE_LOG), "where the small oak stood is " + level.getBlockState(small) + ", not the giant's trunk");
				int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(small).inflate(8)).stream()
					.filter(item -> item.getItem().is(Items.OAK_LOG)).mapToInt(item -> item.getItem().getCount()).sum();
				check(dropped == 5, "the small oak's 5 logs dropped " + dropped);
				check(logs(level, built) == 5, "an oak with a plank built on it was smashed: " + logs(level, built) + " of its 5 logs stand");
				check(level.getBlockState(giant.offset(4, 0, 0)).is(Blocks.SPRUCE_LOG), "poppies stopped the trunk: " + level.getBlockState(giant.offset(4, 0, 0)));
			});
			check(quiet != null && loud != null, "nothing was heard of a tree landing");
			check(loud.volume() > quiet.volume() * 1.5F && loud.pitch() < quiet.pitch() && loud.thud() && !quiet.thud(),
				"a giant lands like " + loud + ", and a birch like " + quiet);
			check(brief != null && drawnOut != null, "nothing was heard of a tree going over");
			check(drawnOut.pitch() < brief.pitch() && drawnOut.volume() > brief.volume() && drawnOut.reach() > brief.reach(),
				"a giant goes over like " + drawnOut + ", and a birch like " + brief);
			check(loud.end() == Crash.End.SPLINTERS, "a giant through another tree lands like " + loud);
			System.out.println("[better-trees test] PASSED BigTreesSmashSmallOnes");
		});
	}

	/** The client has it as a composed sound, of sounds the game has. */
	static void composed(ClientGameTestContext context, String name) {
		// Pandorical's client classes are not on this test's compile path, so it is asked by name.
		Object sound = context.computeOnClient(client -> call("justfatlard.pandorical.client.ambience.Strands", null, "composed",
			Identifier.fromNamespaceAndPath("better-trees-justfatlard", name)));
		check(sound != null, "the " + name + " was not loaded as a composed sound");
		for (Object of : (List<?>) context.computeOnClient(client -> call(sound.getClass().getName(), sound, "sounds"))) {
			check(context.computeOnClient(client -> client.getSoundManager().getSoundEvent((Identifier) of)) != null,
				"the " + name + " names " + of + ", which the game has no sound for");
		}
	}

	static Object call(String type, Object on, String method, Object... args) {
		try {
			for (var each : Class.forName(type).getMethods()) if (each.getName().equals(method) && each.getParameterCount() == args.length) return each.invoke(on, args);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not ask Pandorical for its sounds", e);
		}
		throw new AssertionError(type + " has no " + method);
	}

	static void fell(Smoke.Session session, BlockPos foot, int thick) {
		session.onServer(server -> {
			session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
			session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
			for (int x = thick - 1; x >= 0; x--) for (int z = thick - 1; z >= 0; z--) {
				check(session.player().gameMode.destroyBlock(foot.offset(x, 0, z)), "the foot at " + foot + " would not break");
			}
			check(Felling.falling() == 1, "the tree at " + foot + " is not falling");
		});
		boolean[] landed = new boolean[1];
		for (int waited = 0; waited < 120 && !landed[0]; waited++) {
			session.waitTicks(1);
			session.onServer(server -> landed[0] = Felling.falling() == 0);
		}
		check(landed[0], "the tree at " + foot + " never landed");
	}

	/** The oak logs left of a tree {@code foot} stood at. */
	private static int logs(ServerLevel level, BlockPos foot) {
		int logs = 0;
		for (int up = 0; up < 5; up++) if (level.getBlockState(foot.above(up)).is(Blocks.OAK_LOG)) logs++;
		return logs;
	}

	static void tree(ServerLevel level, BlockPos foot, int tall, int thick, Block log, Block leaves) {
		for (int up = 0; up < tall; up++) for (int x = 0; x < thick; x++) for (int z = 0; z < thick; z++) level.setBlockAndUpdate(foot.offset(x, up, z), log.defaultBlockState());
		for (int up = tall - 2; up <= tall; up++) for (int x = -1; x <= thick; x++) for (int z = -1; z <= thick; z++) {
			BlockPos at = foot.offset(x, up, z);
			if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
