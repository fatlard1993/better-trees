package justfatlard.better_trees.gametest;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Crash;
import justfatlard.better_trees.felling.Creak;
import justfatlard.better_trees.felling.Felling;
import justfatlard.better_trees.felling.Heard;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * How a tree goes over is by its size, and how it lands by its size and what it comes down on: grass,
 * stone or another tree. Every sound chosen between is one the client has.
 */
public final class TreesSoundTheirSize implements FabricClientGameTest {
	private record Case(String what, int tall, int thick, Block ground, boolean through, Creak.Start start, Crash.End end) {}

	private static final List<Case> CASES = List.of(
		new Case("a small tree on grass", 6, 1, null, false, Creak.Start.SNAPS, Crash.End.BRANCHES),
		new Case("a small tree on stone", 6, 1, Blocks.STONE, false, Creak.Start.SNAPS, Crash.End.CRASH),
		new Case("a small tree on a plank floor", 6, 1, Blocks.OAK_PLANKS, false, Creak.Start.SNAPS, Crash.End.CRASH),
		new Case("a thick tree on sand", 10, 2, Blocks.SAND, false, Creak.Start.TEARS, Crash.End.TRUNK),
		new Case("a big tree on grass", 16, 2, null, false, Creak.Start.CRACKS, Crash.End.TRUNK),
		new Case("a big tree through another", 16, 2, null, true, Creak.Start.CRACKS, Crash.End.SPLINTERS),
		new Case("a giant on grass", 42, 2, null, false, Creak.Start.GROANS, Crash.End.TRUNK));

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> {
				home.set(session.player().blockPosition());
				session.player().setGameMode(GameType.SURVIVAL);
			});
			for (int i = 0; i < CASES.size(); i++) {
				Case each = CASES.get(i);
				BlockPos foot = home.get().offset(6, 0, 10 * i - 30);
				session.onServer(server -> session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5));
				session.waitTicks(10);
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					if (each.ground != null) for (BlockPos at : BlockPos.betweenClosed(foot.offset(each.thick, -1, -2), foot.offset(each.tall + 3, -1, 3))) {
						level.setBlockAndUpdate(at, each.ground.defaultBlockState());
					}
					BigTreesSmashSmallOnes.tree(level, foot, each.tall, each.thick, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
					if (each.through) BigTreesSmashSmallOnes.tree(level, foot.offset(8, 0, 0), 5, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
				});
				Felling.lastCrash = null;
				BigTreesSmashSmallOnes.fell(session, foot, each.thick);
				check(Felling.lastCreak != null && Felling.lastCreak.start() == each.start, each.what + " goes over like " + Felling.lastCreak);
				check(Felling.lastCrash != null && Felling.lastCrash.end() == each.end, each.what + " lands like " + Felling.lastCrash);
			}
			Vec3 ear = new Vec3(5, 70, 5);
			check(Math.abs(Heard.nearer(ear, ear.add(0, 0, 40), 80).distanceTo(ear) - 8) < 0.01, "a sound half its reach off is not half as loud");
			check(Heard.nearer(ear, ear.add(9, 0, 0), 16).distanceTo(ear) > 8.99, "a sound that carries no further than the game's is moved");
			for (String name : List.of("creak", "creak_after", "start_tear", "start_crack", "start_groan", "thud", "land_branches", "land_trunk", "land_splinters")) {
				BigTreesSmashSmallOnes.composed(context, name);
			}
			System.out.println("[better-trees test] PASSED TreesSoundTheirSize");
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
