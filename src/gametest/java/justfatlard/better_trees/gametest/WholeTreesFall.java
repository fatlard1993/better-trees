package justfatlard.better_trees.gametest;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import justfatlard.better_trees.felling.Felling;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.WorkRightsApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * Chop a birch at its foot with an axe and the whole tree comes down: every log of it gone from where
 * it stood and its crown off the sky, its trunk lying flat on the far side from whoever swung as logs
 * on their side, starting right beside the stump, and the axe worn only the one point the swing cost,
 * so an axe all but worn out still fells a whole tree. The leaves the tree fell onto break; the rest
 * lie with the trunk as the crown stood, each read by decay at its true distance from wood, and stay
 * there long after decay would have taken a leaf out of reach of wood. A log over a dip settles into it; a log whose place in the row is taken
 * snaps off and drops, and the thing there stays. A dark oak, standing on four logs, stands until the
 * last of them is cut. With the player's own setting off, or sneaking, the same swing takes one log
 * and the rest stands; a place it would land that somebody's work rights guard keeps the whole tree
 * standing. The guard is a stand-in, set by the test. However big a tree is, it falls whole: a giant
 * of more logs than any limit the mod ever set comes down from one cut like the birch. Its branches lie
 * as they grew: one reaching out sideways lies sideways, one reaching back toward the player stands up
 * off the trunk and is no tree to fell again, and only the one on the underside, driven into the
 * ground, breaks off.
 */
public final class WholeTreesFall implements FabricClientGameTest {
	/** The one place the stand-in guard refuses, while set. */
	private static final AtomicReference<BlockPos> GUARDED = new AtomicReference<>();

	static {
		PandoricalApi.workRights().register(new WorkRightsApi.Rights() {
			@Override
			public boolean refusesBreaking(ServerLevel level, UUID owner, BlockPos pos, BlockState state) {
				return pos.equals(GUARDED.get());
			}
		});
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "better-trees-justfatlard", session -> {
			AtomicReference<BlockPos> home = new AtomicReference<>();
			session.onServer(server -> home.set(session.player().blockPosition()));
			console(session, "gamemode survival @a");
			console(session, "gamerule spawn_mobs false");
			BlockPos felled = home.get().offset(10, 0, 0);
			BlockPos kept = home.get().offset(10, 0, 16);
			BlockPos sneaked = home.get().offset(10, 0, 32);
			BlockPos worn = home.get().offset(10, 0, 48);
			BlockPos blocked = home.get().offset(10, 0, 64);
			BlockPos guarded = home.get().offset(10, 0, 80);
			BlockPos crowned = home.get().offset(10, 0, -16);
			BlockPos dipped = home.get().offset(10, 0, -32);
			BlockPos dark = home.get().offset(10, 0, -52);
			BlockPos thicket = home.get().offset(10, 0, -72);
			BlockPos neighbour = thicket.south(4);
			BlockPos giant = home.get().offset(10, 0, -100);
			BlockPos limbed = home.get().offset(10, 0, -120);
			for (BlockPos at : new BlockPos[] {felled, kept, sneaked, worn, blocked, guarded, crowned, dipped, thicket, neighbour}) {
				console(session, "place feature minecraft:birch %d %d %d".formatted(at.getX(), at.getY(), at.getZ()));
			}
			console(session, "place feature minecraft:dark_oak %d %d %d".formatted(dark.getX(), dark.getY(), dark.getZ()));
			session.waitTicks(20);

			// The tree falls.
			AtomicInteger logs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				logs.set(count(level, felled, true));
				check(logs.get() >= 4, "no birch grew at " + felled + ": " + logs.get() + " logs");
				check(count(level, felled, false) >= 4, "the birch at " + felled + " grew no crown");
				ServerPlayer player = session.player();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(player.gameMode.destroyBlock(felled), "the birch's foot at " + felled + " would not break");
				check(count(level, felled, true) == 0, "logs were left standing at " + felled + " as the tree was cut: "
					+ count(level, felled, true));
				check(Felling.falling() == 1, "the tree is not falling where anybody can see it, but " + Felling.falling());
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the tree never landed");
				check(count(level, felled.above(), true) == 0, "logs stand at " + felled + " after the fall");
				check(leaves(level, felled.offset(-5, 3, -5), felled.offset(5, 14, 5)) == 0, "leaves hang at " + felled
					+ " after the fall: " + leaves(level, felled.offset(-5, 3, -5), felled.offset(5, 14, 5)));
				// The player stood west of it, so it lies east along the ground. It dropped onto the stump
				// before it tipped, so the trunk starts right beside the stump, at the cut's height.
				check(level.getBlockState(felled.east()).is(Blocks.BIRCH_LOG), "no log lies right beside the stump at "
					+ felled.east() + ": " + level.getBlockState(felled.east()));
				for (int i = 1; i < logs.get(); i++) {
					var lying = level.getBlockState(felled.east(i));
					check(lying.is(Blocks.BIRCH_LOG) && lying.getValue(BlockStateProperties.AXIS) == Direction.Axis.X,
						"the trunk does not lie flat east of " + felled + ": " + felled.east(i) + " holds " + lying);
				}
				check(!level.getBlockState(felled.east(logs.get())).is(BlockTags.LOGS), "the trunk lies longer than the tree stood");
				BlockPos misread = misread(level, felled.offset(0, -1, -5), felled.offset(16, 6, 5));
				check(misread == null, "a leaf of the birch at " + felled + " landed out of reach of wood, or reads the wrong distance from it, at " + misread);
				AABB around = new AABB(felled).inflate(16, 12, 7);
				int dropped = items(level, around, Items.BIRCH_LOG);
				check(dropped == 1, "only the cut log should drop, and " + dropped + " birch logs lie as drops");
				ItemStack axe = session.player().getMainHandItem();
				check(axe.getDamageValue() == 1, "felling " + logs.get() + " logs with one swing wore the axe "
					+ axe.getDamageValue() + " points");
			});

			// A fallen trunk is wood on the ground, not a tree: chopping it takes the one log, and nothing falls again.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				var lying = level.getBlockState(felled.east());
				check(!justfatlard.better_trees.api.TreeFelling.fells(session.player(), lying),
					"Better Trees says it would fell the fallen trunk at " + felled.east() + ": " + lying);
				check(session.player().gameMode.destroyBlock(felled.east()), "the fallen log at " + felled.east() + " would not break");
				check(Felling.falling() == 0, "chopping the fallen trunk at " + felled.east() + " felled it again");
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (int i = 2; i < logs.get(); i++) {
					check(level.getBlockState(felled.east(i)).is(Blocks.BIRCH_LOG), "chopping one fallen log took more of the trunk: "
						+ felled.east(i) + " holds " + level.getBlockState(felled.east(i)));
				}
			});

			// The player has turned it off for themselves, as they would: one log, as ever.
			session.command("pandorical settings better-trees-justfatlard felling false");
			oneLog(session, kept);

			// On again, but sneaking: one log.
			session.command("pandorical settings better-trees-justfatlard felling true");
			session.onServer(server -> session.player().setShiftKeyDown(true));
			oneLog(session, sneaked);
			session.onServer(server -> session.player().setShiftKeyDown(false));

			// An axe with two uses left fells a whole tree with one of them, and keeps the other.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(count(level, worn, true) >= 4, "no birch grew at " + worn);
				ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
				axe.setDamageValue(axe.getMaxDamage() - 2);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, axe);
				check(session.player().gameMode.destroyBlock(worn), "the birch's foot at " + worn + " would not break");
				check(Felling.falling() == 1, "an axe with two uses left did not fell the birch at " + worn);
				ItemStack after = session.player().getMainHandItem();
				check(!after.isEmpty() && after.getMaxDamage() - after.getDamageValue() == 1,
					"felling with an axe of two uses left left it " + (after.isEmpty() ? "broken" : after.getMaxDamage() - after.getDamageValue() + " uses"));
			});
			session.waitTicks(60);

			// Something standing where a log would land: that log drops, and the stone stays.
			AtomicInteger blockedLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				blockedLogs.set(count(level, blocked, true));
				check(blockedLogs.get() >= 4, "no birch grew at " + blocked);
				level.setBlockAndUpdate(blocked.east(3), Blocks.STONE.defaultBlockState());
				// West of it, as for the first, so it falls east.
				session.player().teleportTo(blocked.getX() - 2.5, blocked.getY(), blocked.getZ() + 0.5);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(blocked), "the birch's foot at " + blocked + " would not break");
				check(Felling.falling() == 1, "a stone in its way kept the birch at " + blocked + " from falling");
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(blocked.east(3)).is(Blocks.STONE), "the fallen trunk took the stone's place at " + blocked.east(3));
				// It snapped at the stone: the pieces either side lie where they fell.
				for (int i = 1; i < blockedLogs.get(); i++) {
					if (i == 3) continue;
					check(level.getBlockState(blocked.east(i)).is(Blocks.BIRCH_LOG), "no log lies at " + blocked.east(i));
				}
				int dropped = items(level, new AABB(blocked).inflate(16, 12, 7), Items.BIRCH_LOG);
				check(dropped == 2, "the cut log and the one the stone stopped should drop, and " + dropped + " did");
			});

			// The crown comes down with it. Leaves level with the trunk or above it lie with it, but not in the
			// stones standing there; those driven below the trunk's row break, even where a ditch has room.
			AtomicInteger crownLeaves = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(count(level, crowned, true) >= 4, "no birch grew at " + crowned);
				crownLeaves.set(count(level, crowned, false));
				// Leaves two blocks to the side of the trunk land two blocks to the side of it, held through the leaves between.
				int aside = 0;
				for (int y = 1; y <= 14; y++) {
					for (int z : new int[] {-2, 2}) if (level.getBlockState(crowned.offset(0, y, z)).getBlock() instanceof LeavesBlock) aside++;
				}
				check(aside > 0, "the birch at " + crowned + " has no leaf two blocks beside its trunk to land beside it");
				for (int x = 1; x <= 12; x++) for (int z : new int[] {-2, -1, 1, 2}) {
					level.setBlockAndUpdate(crowned.offset(x, -1, z), Blocks.AIR.defaultBlockState());
				}
				// Stones beside where the trunk will lie, level with it, where leaves from over the trunk come down.
				for (int x = 3; x <= 6; x++) level.setBlockAndUpdate(crowned.offset(x, 0, 1), Blocks.STONE.defaultBlockState());
				fell(session, crowned);
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch at " + crowned + " never landed");
				for (int x = 1; x <= 12; x++) for (int z : new int[] {-2, -1, 1, 2}) {
					BlockPos ditch = crowned.offset(x, -1, z);
					check(!(level.getBlockState(ditch).getBlock() instanceof LeavesBlock), "a leaf of the birch at " + crowned
						+ " lies below the row its trunk lies in, at " + ditch);
				}
				for (int x = 3; x <= 6; x++) {
					check(level.getBlockState(crowned.offset(x, 0, 1)).is(Blocks.STONE), "a leaf of the birch at " + crowned
						+ " landed in the stone at " + crowned.offset(x, 0, 1));
				}
				int lying = leaves(level, crowned.offset(1, 0, -3), crowned.offset(12, 3, 3));
				check(lying >= 4, "the birch at " + crowned + " landed with " + lying + " of its " + crownLeaves.get() + " leaves");
				check(lying < crownLeaves.get(), "every one of the birch at " + crowned + "'s " + crownLeaves.get()
					+ " leaves landed, the side it fell onto too");
				int besideIt = 0;
				for (int x = 1; x <= 12; x++) for (int z : new int[] {-2, 2}) {
					if (level.getBlockState(crowned.offset(x, 0, z)).getBlock() instanceof LeavesBlock) besideIt++;
				}
				check(besideIt > 0, "the birch at " + crowned + " landed with none of its leaves two blocks beside its trunk: the crown lies narrower than it stood");
				// Read by decay at its true distance from wood, so nothing but chopping the wood away takes it.
				BlockPos misread = misread(level, crowned.offset(0, -1, -5), crowned.offset(16, 6, 5));
				check(misread == null, "a leaf of the birch at " + crowned + " landed out of reach of wood, or reads "
					+ (misread == null ? "" : level.getBlockState(misread).getValue(LeavesBlock.DISTANCE)) + " from it, at " + misread);
				crownLeaves.set(lying);
			});
			// Long past the tick decay would take them on, the leaves of the fallen crown are still there.
			session.waitTicks(200);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				int lying = leaves(level, crowned.offset(1, 0, -3), crowned.offset(12, 3, 3));
				check(lying == crownLeaves.get(), "the birch at " + crowned + " landed with " + crownLeaves.get()
					+ " leaves, and " + lying + " are left ten seconds on");
			});

			// Over a dip, a trunk log settles into it rather than bridging it.
			AtomicInteger dippedLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				dippedLogs.set(count(level, dipped, true));
				check(dippedLogs.get() >= 4, "no birch grew at " + dipped);
				level.setBlockAndUpdate(dipped.east(2).below(), Blocks.AIR.defaultBlockState());
				fell(session, dipped);
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch at " + dipped + " never landed");
				check(level.getBlockState(dipped.east(2).below()).is(Blocks.BIRCH_LOG), "the log over the dip at "
					+ dipped.east(2).below() + " did not settle into it: it holds " + level.getBlockState(dipped.east(2).below()));
				check(!level.getBlockState(dipped.east(2)).is(BlockTags.LOGS), "a log bridges the dip at " + dipped.east(2));
				for (int i = 1; i < dippedLogs.get(); i++) {
					if (i == 2) continue;
					check(level.getBlockState(dipped.east(i)).is(Blocks.BIRCH_LOG), "no log lies at " + dipped.east(i)
						+ " beside the dip");
				}
			});

			// A dark oak stands on four logs: it stands while any of them does, and falls when the last is cut.
			AtomicReference<BlockPos> corner = new AtomicReference<>();
			AtomicInteger darkLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				int west = Integer.MAX_VALUE;
				int north = Integer.MAX_VALUE;
				int feet = 0;
				for (BlockPos pos : BlockPos.betweenClosed(dark.offset(-1, 0, -1), dark.offset(1, 0, 1))) {
					if (!level.getBlockState(pos).is(Blocks.DARK_OAK_LOG)) continue;
					feet++;
					west = Math.min(west, pos.getX());
					north = Math.min(north, pos.getZ());
				}
				check(feet == 4, "the dark oak at " + dark + " stands on " + feet + " logs, not four");
				BlockPos nw = new BlockPos(west, dark.getY(), north);
				for (BlockPos foot : new BlockPos[] {nw, nw.east(), nw.south(), nw.south().east()}) {
					check(level.getBlockState(foot).is(Blocks.DARK_OAK_LOG), "the dark oak at " + dark
						+ " does not stand on a 2x2 trunk: " + foot + " holds " + level.getBlockState(foot));
				}
				corner.set(nw);
				darkLogs.set(count(level, nw, true));
				session.player().teleportTo(nw.getX() - 2.5, nw.getY(), nw.getZ() + 1.0);
				// The far side first, so the last cut is on the near side: the tree still turns about the far edge.
				BlockPos[] cuts = {nw.east(), nw.south().east(), nw.south(), nw};
				for (int i = 0; i < cuts.length; i++) {
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(cuts[i]), "the dark oak's foot at " + cuts[i] + " would not break");
					if (i < cuts.length - 1) {
						check(Felling.falling() == 0, "the dark oak at " + nw + " fell with " + (i + 1) + " of its four feet cut");
						check(count(level, nw, true) == darkLogs.get() - i - 1, "cutting " + (i + 1) + " of the dark oak's feet at "
							+ nw + " took more than that: " + count(level, nw, true) + " of " + darkLogs.get() + " logs stand");
					} else {
						check(Felling.falling() == 1, "the dark oak at " + nw + " stands with all four feet cut");
					}
				}
			});
			session.waitTicks(80);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos nw = corner.get();
				check(Felling.falling() == 0, "the dark oak at " + nw + " never landed");
				for (BlockPos pos : BlockPos.betweenClosed(nw.above(), nw.offset(1, 20, 1))) {
					check(!level.getBlockState(pos).is(BlockTags.LOGS), "a log still stands at " + pos.immutable()
						+ " in the dark oak's trunk");
				}
				// Its four columns lie two by two, right beside the stump: the near two on the ground, the far two on them.
				for (BlockPos lying : new BlockPos[] {nw.east(2), nw.east(2).south(), nw.east(2).above(), nw.east(2).south().above()}) {
					var state = level.getBlockState(lying);
					check(state.is(Blocks.DARK_OAK_LOG) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.X,
						"the dark oak's trunk does not lie beside its stump: " + lying + " holds " + state);
				}
			});

			// Two birches whose crowns run together, as in any dense forest: the cut one falls with its own
			// side of the canopy, and the neighbour keeps its side whole.
			AtomicInteger neighbourLeaves = new AtomicInteger();
			AtomicInteger neighbourLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(count(level, thicket, true) >= 4 && count(level, neighbour, true) >= 4, "no pair of birches grew at " + thicket);
				int seam = 0;
				for (BlockPos pos : BlockPos.betweenClosed(thicket.offset(-2, 1, 1), thicket.offset(2, 14, 3))) {
					if (level.getBlockState(pos).getBlock() instanceof LeavesBlock) seam++;
				}
				check(seam > 0, "the birches at " + thicket + " and " + neighbour + " grew no leaves between them");
				neighbourLeaves.set(leaves(level, neighbour.offset(-3, 1, -1), neighbour.offset(3, 14, 3)));
				neighbourLogs.set(trunk(level, neighbour));
				fell(session, thicket);
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the birch at " + thicket + " never landed");
				int over = leaves(level, thicket.offset(-3, 3, -3), thicket.offset(3, 14, 1));
				check(over == 0, "leaves of the birch at " + thicket + " hang where it stood: " + over);
				int ownSide = leaves(level, neighbour.offset(-3, 1, -1), neighbour.offset(3, 14, 3));
				check(ownSide == neighbourLeaves.get(), "the neighbour at " + neighbour + " lost leaves of its own side: "
					+ ownSide + " of " + neighbourLeaves.get() + " left");
				check(trunk(level, neighbour) == neighbourLogs.get(), "the neighbour at " + neighbour + " fell with it");
			});

			// A giant: a trunk under a mass of 1,134 logs and a crown, more than the 1,024 felling was ever let take.
			AtomicInteger giantLogs = new AtomicInteger();
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (BlockPos pos : BlockPos.betweenClosed(giant.offset(-6, 0, -6), giant.offset(6, 22, 6))) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				BlockState log = Blocks.BIRCH_LOG.defaultBlockState();
				for (int y = 0; y < 4; y++) {
					level.setBlock(giant.above(y), log, Block.UPDATE_CLIENTS);
					giantLogs.incrementAndGet();
				}
				for (BlockPos pos : BlockPos.betweenClosed(giant.offset(-4, 4, -4), giant.offset(4, 17, 4))) {
					level.setBlock(pos, log, Block.UPDATE_CLIENTS);
					giantLogs.incrementAndGet();
				}
				BlockState leaf = Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
				for (BlockPos pos : BlockPos.betweenClosed(giant.offset(-4, 18, -4), giant.offset(4, 18, 4))) {
					level.setBlock(pos, leaf, Block.UPDATE_CLIENTS);
				}
				check(giantLogs.get() > 1024, "the giant at " + giant + " has only " + giantLogs.get() + " logs");
				fell(session, giant);
			});
			session.waitTicks(80);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the giant at " + giant + " never landed");
				// Lying, its mass reaches four up from the trunk's row, back into where it stood: above that, nothing is left.
				for (BlockPos pos : BlockPos.betweenClosed(giant.offset(-4, 5, -4), giant.offset(4, 18, 4))) {
					check(!level.getBlockState(pos).is(BlockTags.LOGS) && !(level.getBlockState(pos).getBlock() instanceof LeavesBlock),
						"the giant at " + giant + " of " + giantLogs.get() + " logs still stands at " + pos.immutable());
				}
				// The half of its mass that came down on top lies as wood; the underside, driven into the ground, broke.
				int lying = 0;
				for (BlockPos pos : BlockPos.betweenClosed(giant.offset(1, 0, -4), giant.offset(18, 4, 4))) {
					if (level.getBlockState(pos).is(Blocks.BIRCH_LOG)) lying++;
				}
				check(lying > giantLogs.get() / 3, "only " + lying + " of the giant's " + giantLogs.get() + " logs lie where it fell");
			});

			// Branches: one north, square to the fall; one west, back toward the player; one east, on the underside.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				for (BlockPos pos : BlockPos.betweenClosed(limbed.offset(-3, 0, -3), limbed.offset(12, 12, 3))) {
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				for (BlockPos pos : BlockPos.betweenClosed(limbed.offset(-3, -2, -3), limbed.offset(12, -1, 3))) {
					level.setBlock(pos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				BlockState log = Blocks.BIRCH_LOG.defaultBlockState();
				for (int y = 0; y <= 8; y++) level.setBlock(limbed.above(y), log, Block.UPDATE_CLIENTS);
				BlockState northward = log.setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
				BlockState eastward = log.setValue(BlockStateProperties.AXIS, Direction.Axis.X);
				level.setBlock(limbed.offset(0, 6, -1), northward, Block.UPDATE_CLIENTS);
				level.setBlock(limbed.offset(0, 6, -2), northward, Block.UPDATE_CLIENTS);
				level.setBlock(limbed.offset(-1, 5, 0), eastward, Block.UPDATE_CLIENTS);
				level.setBlock(limbed.offset(-2, 5, 0), eastward, Block.UPDATE_CLIENTS);
				level.setBlock(limbed.offset(1, 7, 0), eastward, Block.UPDATE_CLIENTS);
				level.setBlock(limbed.offset(2, 7, 0), eastward, Block.UPDATE_CLIENTS);
				BlockState leaf = Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
				for (BlockPos pos : BlockPos.betweenClosed(limbed.offset(-1, 9, -1), limbed.offset(1, 9, 1))) {
					level.setBlock(pos, leaf, Block.UPDATE_CLIENTS);
				}
				Felling.snapsByChance = false;
				try {
					fell(session, limbed);
				} finally {
					Felling.snapsByChance = true;
				}
			});
			session.waitTicks(60);
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				check(Felling.falling() == 0, "the limbed birch at " + limbed + " never landed");
				for (BlockPos lies : new BlockPos[] {limbed.offset(6, 0, -1), limbed.offset(6, 0, -2)}) {
					var state = level.getBlockState(lies);
					check(state.is(Blocks.BIRCH_LOG) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Z,
						"the branch square to the fall does not lie as it grew: " + lies + " holds " + state);
				}
				for (BlockPos stands : new BlockPos[] {limbed.offset(5, 1, 0), limbed.offset(5, 2, 0)}) {
					var state = level.getBlockState(stands);
					check(state.is(Blocks.BIRCH_LOG) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y,
						"the branch that reached back does not stand up off the trunk: " + stands + " holds " + state);
				}
				int dropped = items(level, new AABB(limbed).inflate(16, 12, 7), Items.BIRCH_LOG);
				check(dropped == 3, "the cut log and the underside branch's two should drop, and " + dropped + " did");
				// The branch standing up is a limb of a fallen tree: chopping it takes one log.
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				check(session.player().gameMode.destroyBlock(limbed.offset(5, 1, 0)), "the standing branch would not break");
				check(Felling.falling() == 0, "chopping the branch standing up off the fallen birch at " + limbed + " felled it");
				check(level.getBlockState(limbed.offset(5, 2, 0)).is(Blocks.BIRCH_LOG), "chopping the standing branch took more than its log");
			});

			// A place it would land that somebody's rights guard: the tree stands, all but the cut log.
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				int guardedLogs = count(level, guarded, true);
				check(guardedLogs >= 4, "no birch grew at " + guarded);
				GUARDED.set(guarded.east(2));
				session.player().teleportTo(guarded.getX() - 2.5, guarded.getY(), guarded.getZ() + 0.5);
				try {
					session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
					check(session.player().gameMode.destroyBlock(guarded), "the birch's foot at " + guarded + " would not break");
					check(Felling.falling() == 0, "the birch at " + guarded + " fell onto a guarded place");
					check(count(level, guarded, true) == guardedLogs - 1, "the birch at " + guarded + " lost more than its cut log: "
						+ count(level, guarded, true) + " of " + guardedLogs + " stand");
					check(level.getBlockState(guarded.east(2)).isAir(), "something was set down on the guarded place");
				} finally {
					GUARDED.set(null);
				}
			});
		});
	}

	private static void oneLog(Smoke.Session session, BlockPos tree) {
		AtomicInteger logs = new AtomicInteger();
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			logs.set(count(level, tree, true));
			check(logs.get() >= 4, "no birch grew at " + tree);
			session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
			check(session.player().gameMode.destroyBlock(tree), "the birch's foot at " + tree + " would not break");
			check(Felling.falling() == 0, "the birch at " + tree + " fell");
		});
		session.waitTicks(40);
		session.onServer(server -> {
			ServerLevel level = server.overworld();
			check(count(level, tree, true) == logs.get() - 1, "chopping one log at " + tree + " left "
				+ count(level, tree, true) + " of its " + logs.get() + " standing");
			check(count(level, tree, false) >= 4, "the birch at " + tree + " lost its crown");
			int dropped = items(level, new AABB(tree).inflate(16, 12, 7), Items.BIRCH_LOG);
			check(dropped == 1, "chopping one log at " + tree + " dropped " + dropped);
		});
	}

	/** Stand west of a birch, so it falls east, and cut its foot. */
	private static void fell(Smoke.Session session, BlockPos tree) {
		session.player().teleportTo(tree.getX() - 2.5, tree.getY(), tree.getZ() + 0.5);
		session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
		check(session.player().gameMode.destroyBlock(tree), "the birch's foot at " + tree + " would not break");
		check(Felling.falling() == 1, "the birch at " + tree + " did not fall");
	}

	/** The leaves in a box, corners included. */
	private static int leaves(ServerLevel level, BlockPos from, BlockPos to) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			if (level.getBlockState(pos).getBlock() instanceof LeavesBlock) found++;
		}
		return found;
	}

	/**
	 * A leaf in the box that is out of decay's reach of a log, or whose distance is not the one decay
	 * counts for it, from logs out through the box's leaves; null for none.
	 */
	private static BlockPos misread(ServerLevel level, BlockPos from, BlockPos to) {
		java.util.Map<BlockPos, Integer> reach = new java.util.HashMap<>();
		java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
		java.util.List<BlockPos> leaves = new java.util.ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			if (!(level.getBlockState(pos).getBlock() instanceof LeavesBlock)) continue;
			leaves.add(pos.immutable());
			for (Direction side : Direction.values()) {
				if (level.getBlockState(pos.relative(side)).is(BlockTags.LOGS)) {
					reach.put(pos.immutable(), 1);
					queue.add(pos.immutable());
					break;
				}
			}
		}
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			for (Direction side : Direction.values()) {
				BlockPos next = at.relative(side);
				if (!(level.getBlockState(next).getBlock() instanceof LeavesBlock) || reach.containsKey(next)) continue;
				reach.put(next, reach.get(at) + 1);
				queue.add(next);
			}
		}
		for (BlockPos leaf : leaves) {
			Integer distance = reach.get(leaf);
			if (distance == null || distance >= LeavesBlock.DECAY_DISTANCE
					|| level.getBlockState(leaf).getValue(LeavesBlock.DISTANCE) != distance) return leaf;
		}
		return null;
	}

	/** The logs in the column a trunk stands in. */
	private static int trunk(ServerLevel level, BlockPos foot) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(foot, foot.above(14))) {
			if (level.getBlockState(pos).is(BlockTags.LOGS)) found++;
		}
		return found;
	}

	/** An operator's command: the player in a test world is not one. */
	private static void console(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	/** The birch logs, or the leaves, round a tree's foot. */
	private static int count(ServerLevel level, BlockPos foot, boolean logs) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-5, 0, -5), foot.offset(5, 14, 5))) {
			var state = level.getBlockState(pos);
			if (logs ? state.is(BlockTags.LOGS) : state.getBlock() instanceof LeavesBlock) found++;
		}
		return found;
	}

	private static int items(ServerLevel level, AABB box, Item item) {
		return level.getEntitiesOfClass(ItemEntity.class, box, entity -> entity.getItem().is(item))
			.stream().mapToInt(entity -> entity.getItem().getCount()).sum();
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
