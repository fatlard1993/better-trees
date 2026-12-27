package justfatlard.better_trees.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.push.DisplaySpins;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * No piece of a falling tree is drawn inside the ground or a hillside, on the way down or once down:
 * each is held where it meets it. On level ground the trunk still comes the whole way over, and
 * against a hill it is left leaning.
 */
public final class FallingTreesStopAtTheGround implements FabricClientGameTest {
	private record Turn(BlockState state, Vec3 at, Vector3f pivot, Vector3f axis, float degrees) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			console(session, "gamerule spawn_mobs false");
			BlockPos flat = home.get().offset(10, 0, 0);
			BlockPos hill = home.get().offset(10, 0, 20);
			console(session, "place feature minecraft:birch %d %d %d".formatted(flat.getX(), flat.getY(), flat.getZ()));
			// A crown filled out to its corners, so pieces come at the steps from every place a birch may have one.
			session.onServer(server -> {
				for (int up = 0; up < 7; up++) server.overworld().setBlockAndUpdate(hill.above(up), Blocks.BIRCH_LOG.defaultBlockState());
				for (int up = 3; up <= 7; up++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
					BlockPos at = hill.offset(x, up, z);
					if (server.overworld().getBlockState(at).isAir()) server.overworld().setBlockAndUpdate(at, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
				}
			});
			session.waitTicks(20);
			// Steps of stone up from three blocks beyond the tree.
			session.onServer(server -> {
				for (int out = 3; out < 14; out++) for (int up = 0; up <= Math.min(out - 3, 8); up++) for (int side = -4; side <= 4; side++) {
					BlockPos step = hill.offset(out, up, side);
					if (!(server.overworld().getBlockState(step).getBlock() instanceof LeavesBlock)) server.overworld().setBlockAndUpdate(step, Blocks.STONE.defaultBlockState());
				}
			});

			for (BlockPos foot : List.of(flat, hill)) {
				session.onServer(server -> {
					session.player().teleportTo(foot.getX() - 2.5, foot.getY(), foot.getZ() + 0.5);
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(foot), "the tree's foot at " + foot + " would not break");
					check(Felling.falling() == 1, "the tree at " + foot + " did not fall");
				});
				List<Turn> turns = new ArrayList<>();
				for (int waited = 0; turns.isEmpty() && waited < 40; waited++) {
					session.waitTicks(1);
					session.onServer(server -> turns.addAll(turning(server.overworld(), foot)));
				}
				check(turns.size() > 10, "only " + turns.size() + " pieces of the tree at " + foot + " turn");
				session.onServer(server -> {
					ServerLevel level = server.overworld();
					int through = 0;
					String first = null;
					float trunk = 0;
					float most = 90;
					for (Turn turn : turns) {
						boolean leaf = turn.state().getBlock() instanceof LeavesBlock;
						if (!leaf) trunk = Math.max(trunk, turn.degrees());
						if (!leaf) most = Math.min(most, turn.degrees());
						for (int part = 0; part <= 20; part++) {
							BlockPos in = inside(level, turn, turn.degrees() * part / 20);
							if (in == null) continue;
							through++;
							if (first == null) first = turn.state().getBlock() + " from " + turn.at() + " is drawn in the " + level.getBlockState(in).getBlock() + " at " + in + ", " + turn.degrees() * part / 20 + " degrees over";
							break;
						}
					}
					check(through == 0, through + " of " + turns.size() + " pieces of the tree at " + foot + " go through what they fall on: " + first);
					if (foot.equals(flat)) check(most == 90, "on level ground a log of the trunk stopped " + most + " degrees over");
					else check(turns.stream().filter(turn -> !(turn.state().getBlock() instanceof LeavesBlock)).map(turn -> Math.round(turn.degrees() * 10)).distinct().count() <= 2,
						"the trunk came apart as it fell: " + turns.stream().filter(turn -> !(turn.state().getBlock() instanceof LeavesBlock)).map(Turn::degrees).toList());
					if (foot.equals(hill)) check(most > 20 && most < 75, "against a hill the trunk was left at " + most + " to " + trunk + " degrees");
				});
				session.waitTicks(80);
				session.onServer(server -> check(Felling.falling() == 0, "the tree at " + foot + " never landed"));
			}
		});
		System.out.println("[better-trees test] PASSED FallingTreesStopAtTheGround");
	}

	/** What each piece has been told to turn by, or nothing while none has been. */
	private static List<Turn> turning(ServerLevel level, BlockPos foot) {
		List<Turn> turns = new ArrayList<>();
		try {
			var field = DisplaySpins.class.getDeclaredField("SPINNING");
			field.setAccessible(true);
			for (Object spin : ((Map<?, ?>) field.get(null)).values()) {
				if (!(part(spin, "entity") instanceof Display.BlockDisplay piece) || !piece.entityTags().contains(Felling.FALLING_TAG)) continue;
				turns.add(new Turn(piece.getBlockState(), piece.position().subtract(0, 1, 0), new Vector3f((Vector3fc) part(spin, "pivot")),
					new Vector3f((Vector3fc) part(spin, "axis")), (float) part(spin, "degreesPerTick") * (int) part(spin, "ticks")));
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not read what the drawing was told", e);
		}
		return turns;
	}

	private static Object part(Object spin, String name) throws ReflectiveOperationException {
		var part = spin.getClass().getDeclaredMethod(name);
		part.setAccessible(true);
		return part.invoke(spin);
	}

	/** The solid block a piece turned this far has any of its middle three fifths in, or null. */
	private static BlockPos inside(ServerLevel level, Turn turn, float degrees) {
		Quaternionf over = new Quaternionf().rotateAxis((float) Math.toRadians(degrees), turn.axis());
		for (int corner = 0; corner < 9; corner++) {
			Vector3f of = corner == 8 ? new Vector3f(0.5F) : new Vector3f((corner & 1) == 0 ? 0.2F : 0.8F, (corner & 2) == 0 ? 0.2F : 0.8F, (corner & 4) == 0 ? 0.2F : 0.8F);
			over.transform(of.sub(turn.pivot())).add(turn.pivot());
			Vec3 at = turn.at().add(of.x, of.y, of.z);
			BlockPos in = BlockPos.containing(at);
			BlockState there = level.getBlockState(in);
			if (there.getBlock() instanceof LeavesBlock || there.canBeReplaced()) continue;
			for (AABB box : there.getCollisionShape(level, in).toAabbs()) {
				if (box.move(in).contains(at)) return in;
			}
		}
		return null;
	}

	/** An operator's command: the player in a test world is not one. */
	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
