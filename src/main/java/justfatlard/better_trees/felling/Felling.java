package justfatlard.better_trees.felling;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.math.Transformation;

import justfatlard.better_trees.LeafKinship;
import justfatlard.better_trees.Main;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.SettingsApi;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cut through the trunk and the whole tree comes down: it drops onto the stump by the height of the
 * cut, tips over away from you, or toward its heavier side if that outweighs you ({@link #lean}), square
 * to the world's grid, and lies on the ground, its trunk as logs
 * on their side, its crown as leaves on the side that did not strike the ground, its branches as
 * they grew, but for those broken off by what they struck.
 *
 * <p><b>Through the trunk.</b> A tree standing on more than one log at the height of the cut (a dark
 * oak, a pale oak, a giant spruce or jungle tree) stands until every one of them is cut: while any log
 * of the tree is left in the cut's layer among the eight blocks round the cut, a swing takes its one
 * log as it always did, and says nothing of the rest. The last cut of the layer fells it. A one-log trunk falls at the first.
 *
 * <p><b>Where it lands.</b> With the cut log gone the tree drops one block onto the stump, then turns a
 * quarter turn about the far edge of its trunk at the cut's height, so the trunk lies along the
 * ground starting right beside the stump, at the height of the cut. The trunk is the cut's column and
 * every column beside it carrying logs straight up from just above the cut, each for as long as its
 * logs run; every other log is a branch.
 *
 * <p><b>Settling.</b> Each trunk log then settles on its own, straight down through open places, until
 * it rests on something: the ground, or a log already settled under it. So a trunk never bridges a
 * dip or hangs off a ledge; it lies along the ground as the ground lies. A trunk log whose place in
 * the row is taken (a stone, a fence, a hillside) <em>snaps</em> there: that log drops as a loose log,
 * the thing in its way is left as it was, and the pieces either side settle as any log does. A log
 * with nothing under it for {@value #DEEPEST} blocks drops as a loose log instead of lying. A trunk
 * thicker than one log is too stiff for that: it settles and breaks in whole lengths ({@link #together}).
 *
 * <p><b>Downhill.</b> What of the trunk comes down more than {@value #BUSTS} blocks below the tree's own
 * foot busts up where it hits, and every branch, nest and leaf over it with it: all of it drops in one
 * heap, where the first log of it struck, rather than lying strewn down the slope in steps.
 *
 * <p><b>The branches.</b> A branch keeps its shape: each of its logs lands where the turn carries
 * it, lowered as a leaf is, turned with it, so a limb that grew out sideways lies sideways and one
 * that grew out toward the player stands up off the trunk. A branch log breaks into a loose log where
 * something stops it: its place is taken, as on the underside, driven into the ground the trunk lies
 * on; or something not of the tree stands anywhere along the arc it swings through on the way down.
 * And one in {@value #SNAPS} snaps from the fall alone. A broken one takes with it every log that hung
 * off it, so nothing is left lying in the air: only a branch still joined to the trunk through logs
 * that landed lies.
 *
 * <p><b>The crown.</b> Every leaf the turn carries to the trunk's lowest lying row or above lands with
 * the trunk, unless the ground's own shape is already there: a leaf whose place is taken, by the terrain,
 * anything standing on it, or the trunk itself, breaks into what decay would have given, saplings and
 * apples and all, and what was there stays. A leaf the turn carries below that row, into the ground
 * the trunk lies on, breaks wherever it lands, open or not: those are the leaves that stood beyond the
 * trunk on the side it fell toward. A leaf that lands is lowered by as much as the trunk log beside it
 * settled (the lowest row's log at the same distance along the trunk, or the nearest one), so the
 * crown stays with its trunk, and its row is measured against the trunk as the turn left it. A leaf
 * stays only within decay's reach of wood: once everything has landed, each leaf's distance is
 * counted as decay counts it, from a log of its own kind on one of its faces (the fallen tree's or
 * any already there, by the kinship decay uses) out through the landed leaves of its kind. One within
 * reach is set down at that distance, so the crown lies as whole as it stood, stays as long as its
 * wood does, and decays as any leaf does once the wood is chopped away; one beyond it breaks into what
 * decay would have given, then and there. It is never made persistent: that is a placed leaf, which
 * would stop a neighbouring tree being felled.
 *
 * <p><b>Its neighbours.</b> A tree coming down through another's crown breaks some of it: one leaf in
 * {@value #SWEPT_BREAKS} that it sweeps through, one in {@value #LANDED_ON_BREAKS} where something of it
 * comes to rest, each breaking as decay would break it when the tree lands. Only natural leaves, and
 * only where the player's work rights reach: a hedge somebody planted is left alone, and so is every
 * log, which holds its own tree up.
 *
 * <p><b>Smaller trees.</b> One it comes down through that weighs a third of it or less is smashed as the
 * fall reaches it: see {@link Smashing}.
 *
 * <p><b>A bee nest.</b> Felling disturbs one as breaking it would: its bees pour out at the cut and
 * go for the player unless it is smoked, and the bees round it are angered. The nest falls with the
 * wood it hangs on, as it hung, lowered as a leaf is, and is set down empty where it lands. It is
 * crushed, giving what breaking it gives, where it is driven below the trunk's row, where its place
 * is taken, or where the wood it hung on broke away.
 *
 * <p><b>Whoever is under it.</b> A log hurts whoever it comes down on, harder the further it swung, and
 * they are left in it to dig out or suffocate; with that turned off they are stepped clear instead.
 *
 * <p><b>Cobwebs.</b> The webs strung to it tear as it starts to fall, giving their string: see
 * {@link HangingWebs}.
 *
 * <p>Blocks are set down only in open places: air, or plants and snow a block would push aside, never
 * water. Every block of the tree, every place it turns to and every place a log or leaf settles into
 * is asked of Pandorical's work rights before the cut; a place taken while it fell gets that block's
 * drops instead.
 *
 * <p>The fall is <em>declared, not streamed</em>. Each block of the tree a player could see becomes a
 * block display standing where the block stood. Its transformation glides it one block down (vanilla's
 * own interpolation, which moves a translation in a straight line at an even speed: a drop, though not
 * one that gathers pace), then Pandorical's display spins turn it, each piece until it meets something
 * solid or has gone the whole quarter ({@link #reach}), then a second glide lowers whatever settles. The client moves them; the server sends each change once. Pandorical's
 * moving structures would draw the tree as one mesh, but a structure only turns about the vertical
 * (a ship yaws; it does not capsize), and a tree toppling is a turn about the horizontal.
 *
 * <p>The tree's blocks leave the world as the cut is made, not when it lands, so the tree cannot be
 * chopped twice, and nothing is left standing in it while the drawing falls. A server that stops
 * mid-fall lands every fall first, so no drawing is saved hanging in the air and no drop is lost.
 */
public final class Felling {
	private Felling() {}

	private static final Logger LOGGER = LoggerFactory.getLogger(Main.MOD_ID);

	/** Marks the drawing of a falling tree, so one a crash saved is known on load and removed. */
	public static final String FALLING_TAG = "better_trees_falling";

	/** How far off somebody has to be able to see the fall for it to be drawn at all. */
	private static final double WATCHED_FROM = 96;

	/** The furthest a fallen log settles down looking for ground before it drops as a loose log instead. */
	static final int DEEPEST = 24;

	/** A trunk coming down further than this below the foot of its tree busts up instead of lying there. */
	static final int BUSTS = 2;

	/** One branch log in this many snaps in the fall with nothing in its way. */
	static final int SNAPS = 12;
	/** For tests: off, a branch breaks only where it strikes something. */
	public static volatile boolean snapsByChance = true;

	/** One leaf of a neighbouring tree in this many breaks as the fall sweeps through it. */
	static final int SWEPT_BREAKS = 3;
	/** And one in this many where something of the fallen tree comes to rest on it. */
	static final int LANDED_ON_BREAKS = 2;

	/** Ticks between the drawing appearing and its drop: long enough for the display to have reached the client, so it glides. */
	private static final int SHOWN = 2;
	/** Ticks the drop onto the stump takes: about what a block takes to fall one block. */
	private static final int DROP = 4;

	private static SettingsApi.Setting<Boolean> allowed;
	private static SettingsApi.Setting<Boolean> wanted;
	private static SettingsApi.Setting<Boolean> hurts;

	/** What a log does to whoever it comes down on, for each block it fell after the first, and the most it does: an anvil's. */
	private static final float HURT_A_BLOCK = 2;
	private static final float HURT_MOST = 40;

	/** Trees falling now, landed in order. */
	private static final List<Fall> FALLING = new ArrayList<>();
	/** The displays drawing them, so a stray one is known on load. */
	private static final Set<UUID> DRAWN = new HashSet<>();
	/** Strays found loading, taken away on the next tick rather than in the middle of their chunk's load. */
	private static final List<Display.BlockDisplay> STRAYS = new ArrayList<>();

	private record Drop(BlockPos at, List<ItemStack> stacks) {}

	/** Where a log comes down, and how far it fell. */
	private record Blow(BlockPos at, int fell) {}

	/** A log or leaf set down at {@code at}, or dropped as {@code stacks} if that place is taken by then. */
	private record Lay(BlockPos at, BlockState state, List<ItemStack> stacks) {}

	/**
	 * One block's drawing: {@code about} is the turn's pivot in its own frame, {@code falls} how far it
	 * comes down, and {@code settle} how far it lowers after a whole turn.
	 */
	private record Piece(Display.BlockDisplay display, Vector3f about, Reach falls, int settle) {}

	/** How far a piece comes down before something solid stops it: whether it drops onto the stump, and how many degrees it turns. */
	record Reach(boolean drops, double degrees) {
		static final Reach WHOLE = new Reach(true, 90);
	}

	/** Where the fall has got to. Each step is told to the clients once, as its tick comes. */
	private enum Stage { SHOWN, DROPPING, TURNING, SETTLING }

	/** {@code spread} is how far the dust of its landing reaches from the middle, sideways. */
	private static final class Fall {
		final ServerLevel level;
		final List<Piece> drawing;
		final Vector3f axis;
		final int turnTicks;
		final long dropsAt;
		final long turnsAt;
		final long settlesAt;
		final long landsAt;
		final List<Lay> lays;
		final List<Drop> drops;
		final List<BlockPos> bruised;
		final Vec3 middle;
		final Vec3 spread;
		final BlockState sound;
		final List<Blow> blows;
		final UUID chopper;
		final List<Smash> smashes;
		final Crash crash;
		final Creak creak;
		final Vec3 cut;
		final boolean dropping;
		/** Where each trunk log that busts up downhill hits. */
		final List<BlockPos> busts;
		Stage stage = Stage.SHOWN;
		int snapped;
		boolean heard;

		Fall(ServerLevel level, List<Piece> drawing, Vector3f axis, int turnTicks, long now, List<Lay> lays,
				List<Drop> drops, List<BlockPos> bruised, Vec3 middle, Vec3 spread, BlockState sound, List<Blow> blows, UUID chopper,
				List<Smash> smashes, Crash crash, Creak creak, Vec3 cut, boolean dropping, List<BlockPos> busts) {
			this.level = level;
			this.drawing = drawing;
			this.axis = axis;
			this.turnTicks = turnTicks;
			int settleTicks = 0;
			for (Piece piece : drawing) settleTicks = Math.max(settleTicks, settleTicks(piece.settle()));
			this.dropsAt = now + SHOWN;
			// One more tick before the turn: the glide is sent with the next tick's entity updates, the spin at once.
			this.turnsAt = dropsAt + DROP + 1;
			this.settlesAt = turnsAt + turnTicks;
			this.landsAt = drawing.isEmpty() ? now : settlesAt + settleTicks;
			this.lays = lays;
			this.drops = drops;
			this.bruised = bruised;
			this.middle = middle;
			this.spread = spread;
			this.sound = sound;
			this.blows = blows;
			this.chopper = chopper;
			this.smashes = smashes;
			this.crash = crash;
			this.creak = creak;
			this.cut = cut;
			this.dropping = dropping;
			this.busts = busts;
		}
	}

	public static void register() {
		allowed = PandoricalApi.settings().serverGroup(Main.MOD_ID, "Better Trees")
			.toggle("fellingAllowed", "Trees fall whole", true)
			.describe("Chopping a tree's trunk with an axe brings the whole tree down. Each player can still turn it off for themselves");
		hurts = PandoricalApi.settings().serverGroup(Main.MOD_ID, "Better Trees")
			.toggle("fallingHurts", "Falling trees hurt", true)
			.describe("A trunk hurts whoever it comes down on, more the higher up the tree it hits them from, and buries them. Off, they are stepped clear");
		wanted = PandoricalApi.settings().group(Main.MOD_ID, "Better Trees")
			.toggle("felling", "Fell whole trees", true)
			.describe("Chop a trunk with an axe and the tree comes down. Sneak to take just the one log")
			.shownWhen(player -> allowed.get(player));

		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer chopper)) return;
			try {
				chopped(server, chopper, pos, state);
			} catch (RuntimeException error) {
				LOGGER.error("[{}] Felling the tree at {} failed", Main.MOD_ID, pos, error);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(Felling::tick);
		// Before the world saves, so the drawings are gone and the drops are lying in it.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> landAll());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			FALLING.clear();
			DRAWN.clear();
			STRAYS.clear();
		});
		// A drawing saved by a server that never stopped cleanly, found as its chunk loads.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Display.BlockDisplay display && display.entityTags().contains(FALLING_TAG)
					&& !DRAWN.contains(display.getUUID())) {
				STRAYS.add(display);
			}
		});
	}

	/**
	 * Whether chopping this log, as this player, now, brings its tree down: if it stands as a tree.
	 * Asked by other mods through {@link justfatlard.better_trees.api.TreeFelling}.
	 *
	 * <p>Only an upright log: one on its side is a fallen trunk or a branch, which comes away alone.
	 * A fallen trunk keeps its crown, so without this every log of it but the last would be held back
	 * by the thick-trunk rule as a trunk not yet cut through, and a branch cut would bring down the wood
	 * above it.
	 */
	public static boolean fells(ServerPlayer player, BlockState state, ItemStack tool) {
		return state.is(BlockTags.LOGS)
			&& (!state.hasProperty(BlockStateProperties.AXIS) || state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y)
			&& !player.isShiftKeyDown()
			&& tool.is(ItemTags.AXES)
			&& allowed.get(player)
			&& wanted.get(player);
	}

	/** A log has just been broken by a player: vanilla has dropped it, and wears the axe for it, the only wear felling costs. */
	static void chopped(ServerLevel level, ServerPlayer player, BlockPos cut, BlockState cutState) {
		ItemStack tool = player.getMainHandItem();
		if (!fells(player, cutState, tool)) return;

		Tree tree = Tree.find(level, cut, cutState).tree();
		if (tree == null) return;

		// A trunk of more than one log stands until the last of them at this height is cut, and says nothing.
		if (!uncut(tree, cut).isEmpty()) return;

		// Away from the player and toward its heavier side, square to the world's grid, so the trunk lies along a row of blocks.
		Vec3 from = Vec3.atCenterOf(cut).subtract(player.getEyePosition());
		if (from.x * from.x + from.z * from.z < 1.0E-4) from = player.getLookAngle();
		from = new Vec3(from.x, 0, from.z).normalize().add(lean(tree, cut));
		Direction nearest = Direction.getApproximateNearest(from.x, 0, from.z);
		Direction toward = nearest.getAxis() == Direction.Axis.Y ? Direction.SOUTH : nearest;
		Vec3 away = Vec3.atLowerCornerOf(toward.getUnitVec3i());

		// It turns about the trunk's far edge, at the cut's height: where its foot is once it has dropped onto the stump.
		Set<BlockPos> trunk = trunk(tree, cut);
		int beyond = 0;
		for (BlockPos log : trunk) beyond = Math.max(beyond, along(log, cut, toward));
		Vec3 pivot = new Vec3(cut.getX() + 0.5 + away.x * (0.5 + beyond), cut.getY(), cut.getZ() + 0.5 + away.z * (0.5 + beyond));
		// The turn that carries straight up to straight away: about up x away, right-handed.
		Vec3 axis = new Vec3(0, 1, 0).cross(away).normalize();

		// Every check before any change: every block and every place one turns to.
		List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(tree.logs.entrySet());
		blocks.addAll(tree.leaves.entrySet());
		blocks.addAll(tree.nests.entrySet());
		Map<BlockPos, BlockPos> turned = new HashMap<>();
		for (Map.Entry<BlockPos, BlockState> block : blocks) {
			BlockPos landing = turned(block.getKey(), pivot, axis);
			if (!level.hasChunkAt(landing)) return;
			if (!mayBreak(level, player, block.getKey(), block.getValue())
					|| !mayBreak(level, player, landing, level.getBlockState(landing))) {
				refused(player);
				return;
			}
			turned.put(block.getKey(), landing);
		}

		// What drops is worked out while it still stands, a trunk log's or a leaf's own drops too, for a
		// place it lands that is taken by then.
		boolean dropping = !player.preventsBlockDrops();
		ItemStack axe = tool.copy();
		Map<BlockPos, List<ItemStack>> stacks = new HashMap<>();
		for (Map.Entry<BlockPos, BlockState> block : blocks) {
			boolean log = tree.logs.containsKey(block.getKey());
			stacks.put(block.getKey(), dropping ? Block.getDrops(block.getValue(), level, block.getKey(), null,
				log ? player : null, log ? axe : ItemStack.EMPTY) : List.of());
		}

		// The cobwebs strung to it, less any that somebody's work rights guard: those stay, and the tree still falls.
		Set<BlockPos> webs = new HashSet<>();
		List<BlockPos> stood = new ArrayList<>(turned.keySet());
		stood.add(cut);
		for (BlockPos web : HangingWebs.of(level, at -> at.equals(cut) || tree.has(at), stood)) {
			if (mayBreak(level, player, web, level.getBlockState(web))) webs.add(web);
		}

		// A quarter turn takes longer the taller the tree, as one falling does.
		int ticks = Math.clamp(Math.round(8 * Math.sqrt(tree.height)), 14, 40);
		// The smaller trees it comes down through. They are standing yet, but will not be there to land on.
		List<Smash> smashes = Smashing.of(level, tree, cut, turned, trunk, pivot, axis, ticks, (at, state) -> mayBreak(level, player, at, state));
		Set<BlockPos> gone = new HashSet<>(webs);
		for (Smash smash : smashes) gone.addAll(smash.blocks.keySet());

		Landing landing = new Landing(level, tree, cut, gone);
		Map<BlockPos, Integer> settled = new HashMap<>();
		List<Drop> drops = new ArrayList<>();
		List<Lay> lays = new ArrayList<>();
		int row = cut.getY();

		// The trunk, lowest first, so a log lying on another settles onto it.
		Direction.Axis lying = toward.getAxis();
		List<BlockPos> trunkLogs = new ArrayList<>(trunk);
		trunkLogs.sort(Comparator.comparingInt((BlockPos log) -> turned.get(log).getY()).thenComparingInt(log -> along(log, cut, toward)));
		TreeMap<Integer, Integer> sinks = new TreeMap<>();
		int holds = stump(level, cut) + BUSTS;
		List<BlockPos> busted = new ArrayList<>();
		BlockPos heap = null;
		Set<BlockPos> laidTrunk = new HashSet<>();
		Map<BlockPos, BlockPos> rests = trunk.stream().anyMatch(log -> !(log.getX() == cut.getX() && log.getZ() == cut.getZ()))
			? together(trunkLogs, turned, landing) : null;
		for (BlockPos log : trunkLogs) {
			BlockPos at = turned.get(log);
			BlockPos rest = rests == null ? landing.settle(at) : rests.get(log);
			boolean over = rest == null && landing.clear(at) && landing.settle(at) == null;
			if (over || rest != null && at.getY() - rest.getY() > holds) {
				int sink = over ? DEEPEST + 1 : at.getY() - rest.getY();
				if (at.getY() == row) sinks.merge(along(at, cut, toward), sink, Math::min);
				settled.put(log, sink);
				if (busted.isEmpty() || along(at, cut, toward) < along(turned.get(busted.getFirst()), cut, toward)) {
					busted.addFirst(log);
					heap = over ? at : rest;
				} else {
					busted.add(log);
				}
				continue;
			}
			if (rest == null) {
				addDrop(drops, at, stacks.get(log));
				continue;
			}
			laidTrunk.add(log);
			BlockState state = tree.logs.get(log);
			if (state.hasProperty(BlockStateProperties.AXIS)) state = state.setValue(BlockStateProperties.AXIS, lying);
			landing.claim(rest);
			lays.add(new Lay(rest, state, stacks.get(log)));
			int sink = at.getY() - rest.getY();
			settled.put(log, sink);
			if (at.getY() == row) sinks.merge(along(at, cut, toward), sink, Math::min);
		}

		for (BlockPos log : busted) addDrop(drops, heap, stacks.get(log));

		// The branches, as they grew, but for what they strike: where they land, on the way down, or by chance.
		List<BlockPos> branchLogs = new ArrayList<>();
		for (BlockPos log : tree.logs.keySet()) if (!trunk.contains(log)) branchLogs.add(log);
		branchLogs.sort(Comparator.comparingInt(log -> turned.get(log).getY()));
		Map<BlockPos, BlockPos> resting = new HashMap<>();
		for (BlockPos log : branchLogs) {
			int sink = nearest(sinks, along(turned.get(log), cut, toward));
			if (sink > holds) {
				settled.put(log, sink);
				continue;
			}
			BlockPos rest = turned.get(log).below(sink);
			if (!landing.clear(rest) || struck(level, tree, cut, gone, log, pivot, axis) || snapsByChance && level.getRandom().nextInt(SNAPS) == 0) continue;
			landing.claim(rest);
			resting.put(log, rest);
		}
		Set<BlockPos> joined = joined(laidTrunk, resting.keySet());
		for (BlockPos log : branchLogs) {
			BlockPos rest = resting.get(log);
			if (rest == null || !joined.contains(log)) {
				if (rest != null) landing.release(rest);
				addDrop(drops, settled.containsKey(log) ? heap : turned.get(log), stacks.get(log));
				continue;
			}
			lays.add(new Lay(rest, turnedLog(tree.logs.get(log), lying), stacks.get(log)));
			settled.put(log, turned.get(log).getY() - rest.getY());
		}

		// The bee nests, with the wood they hang off: crushed where they cannot land, or where that wood broke away.
		Set<BlockPos> landedWood = new HashSet<>(laidTrunk);
		for (BlockPos log : branchLogs) if (resting.containsKey(log) && joined.contains(log)) landedWood.add(log);
		for (Map.Entry<BlockPos, BlockState> nest : tree.nests.entrySet()) {
			BlockPos at = turned.get(nest.getKey());
			int sink = nearest(sinks, along(at, cut, toward));
			if (sink > holds) {
				addDrop(drops, heap, stacks.get(nest.getKey()));
				settled.put(nest.getKey(), sink);
				continue;
			}
			BlockPos rest = at.below(sink);
			if (at.getY() < row || !hangsOn(nest.getKey(), landedWood) || !landing.clear(rest)) {
				addDrop(drops, at, stacks.get(nest.getKey()));
				continue;
			}
			landing.claim(rest);
			lays.add(new Lay(rest, nest.getValue(), stacks.get(nest.getKey())));
			settled.put(nest.getKey(), sink);
		}

		// The crown: below the trunk's row it breaks, at or above it lands with the trunk, where the ground leaves room.
		List<Map.Entry<BlockPos, BlockState>> leaves = new ArrayList<>(tree.leaves.entrySet());
		leaves.sort(Comparator.comparingInt(leaf -> turned.get(leaf.getKey()).getY()));
		for (Map.Entry<BlockPos, BlockState> leaf : leaves) {
			BlockPos at = turned.get(leaf.getKey());
			int sink = nearest(sinks, along(at, cut, toward));
			if (sink > holds) {
				addDrop(drops, heap, stacks.get(leaf.getKey()));
				settled.put(leaf.getKey(), sink);
				continue;
			}
			if (at.getY() < row) {
				addDrop(drops, at, stacks.get(leaf.getKey()));
				continue;
			}
			BlockPos rest = at.below(sink);
			// Wood crushes a flower or a crop where it lands. A leaf is not heavy enough, and breaks on it.
			BlockState onto = level.getBlockState(rest);
			if (!landing.clear(rest) || Tree.plant(onto) && !onto.canBeReplaced() && !gone.contains(rest)) {
				addDrop(drops, rest, stacks.get(leaf.getKey()));
				continue;
			}
			landing.claim(rest);
			lays.add(new Lay(rest, turned(leaf.getValue(), axis), stacks.get(leaf.getKey())));
			settled.put(leaf.getKey(), sink);
		}

		// And every place something settles into is asked as well, before anything changes.
		for (Lay lay : lays) {
			if (!mayBreak(level, player, lay.at(), level.getBlockState(lay.at()))) {
				refused(player);
				return;
			}
		}

		// The neighbours it sweeps through and comes down on, what of them breaks rolled now.
		List<BlockPos> bruised = bruised(level, player, tree, blocks, turned, lays, drops, pivot, axis);

		// The drawing, before the blocks go, so it is lit as the tree was.
		List<Display.BlockDisplay> displays = watched(level, pivot) ? draw(level, tree, blocks, cut) : List.of();
		// How far each comes down, while what would stop it can still be told from the tree.
		Map<BlockPos, Reach> reaches = new HashMap<>();
		Map<BlockPos, VoxelShape> met = new HashMap<>();
		if (!displays.isEmpty()) {
			Function<BlockPos, VoxelShape> solid = at -> met.computeIfAbsent(at,
				there -> there.equals(cut) || tree.has(there) || gone.contains(there) ? Shapes.empty() : solid(level, there));
			for (BlockPos log : trunk) reaches.put(log, reach(log, pivot, away, solid));
			TreeMap<Integer, Double> leans = leans(trunk, laidTrunk, reaches);
			for (Display.BlockDisplay display : displays) {
				BlockPos of = display.blockPosition();
				Reach alone = reaches.containsKey(of) ? reaches.get(of) : reach(of, pivot, away, solid);
				Integer beside = leans.floorKey(of.getY());
				double lean = leans.get(beside == null ? leans.firstKey() : beside);
				reaches.put(of, new Reach(alone.drops(), trunk.contains(of) ? lean : Math.min(alone.degrees(), lean)));
			}
		}

		for (Map.Entry<BlockPos, BlockState> nest : tree.nests.entrySet()) disturb(level, player, nest.getKey(), nest.getValue());
		for (BlockPos web : webs) level.destroyBlock(web, dropping, player);
		for (Map.Entry<BlockPos, BlockState> block : blocks) {
			level.setBlock(block.getKey(), block.getValue().getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		}
		for (BlockState log : tree.logs.values()) {
			player.awardStat(Stats.BLOCK_MINED.get(log.getBlock()));
			player.causeFoodExhaustion(0.005F);
		}

		// The pivot in each display's own frame, which is the block's frame lowered by the drop.
		Vec3 dropped = pivot.add(0, 1, 0);
		List<Piece> drawing = new ArrayList<>(displays.size());
		for (Display.BlockDisplay display : displays) {
			BlockPos of = display.blockPosition();
			Reach falls = reaches.get(of);
			drawing.add(new Piece(display, new Vector3f((float) (dropped.x - display.getX()), (float) (dropped.y - display.getY()),
				(float) (dropped.z - display.getZ())), falls, falls.degrees() < 90 ? 0 : settled.getOrDefault(of, 0)));
		}

		// Every log of it, whether it lies or breaks there; how high it stood over the cut is how far it swung down.
		List<Blow> blows = new ArrayList<>();
		for (BlockPos log : tree.logs.keySet()) blows.add(new Blow(turned.get(log).below(settled.getOrDefault(log, 0)), log.getY() - row));

		Vec3 middle = landing(Vec3.atCenterOf(cut.above(tree.height / 2)).subtract(0, 1, 0), pivot, axis);
		Vec3 spread = new Vec3(Math.max(1, Math.abs(away.x) * tree.height / 2.0), 0.5,
			Math.max(1, Math.abs(away.z) * tree.height / 2.0));
		long whole = lays.stream().filter(lay -> lay.state().is(BlockTags.LOGS)).count();
		double broken = tree.logs.size() - whole + Tree.LEAF_WEIGHS * bruised.size();
		for (Smash smash : smashes) broken += smash.weight;
		Crash crash = Crash.of(tree.weight(), broken, !smashes.isEmpty(), hard(level, lays, at -> tree.has(at) || at.equals(cut) || gone.contains(at)));
		Fall fall = new Fall(level, drawing, new Vector3f((float) axis.x, (float) axis.y, (float) axis.z), ticks,
			level.getServer().getTickCount(), lays, drops, bruised, middle, spread, cutState, blows, player.getUUID(), smashes,
			crash, Creak.of(tree.weight(), DROP + ticks, crash), Vec3.atCenterOf(cut), dropping,
			busted.stream().map(log -> turned.get(log).below(settled.get(log))).toList());
		if (drawing.isEmpty()) {
			land(fall);
			return;
		}
		FALLING.add(fall);
	}

	/** How many blocks of the tree are left standing under the cut: its logs, or the roots it stands up on. */
	private static int stump(ServerLevel level, BlockPos cut) {
		int stump = 0;
		while (stump < DEEPEST) {
			BlockState under = level.getBlockState(cut.below(stump + 1));
			if (!under.is(BlockTags.LOGS) && !under.is(Blocks.MANGROVE_ROOTS) && !under.is(Blocks.MUDDY_MANGROVE_ROOTS)) break;
			stump++;
		}
		return stump;
	}

	/** Whether most of what its logs come to rest on is stone or wood, rather than earth, sand, snow or leaves. */
	private static boolean hard(ServerLevel level, List<Lay> lays, Predicate<BlockPos> going) {
		int hard = 0, soft = 0;
		for (Lay lay : lays) {
			BlockPos under = lay.at().below();
			if (!lay.state().is(BlockTags.LOGS) || going.test(under)) continue;
			BlockState ground = level.getBlockState(under);
			if (ground.getCollisionShape(level, under).isEmpty()) continue;
			if (ground.is(BlockTags.MINEABLE_WITH_PICKAXE) || ground.is(BlockTags.MINEABLE_WITH_AXE)) hard++;
			else soft++;
		}
		return hard > soft;
	}

	/**
	 * A nest shaken out of its tree, as breaking it would: every bee in it comes out, and goes for the
	 * player unless the nest is smoked, and the bees round it are angered too. It falls empty, and its
	 * bees find it again where it lies.
	 */
	private static void disturb(ServerLevel level, ServerPlayer player, BlockPos at, BlockState state) {
		if (level.getBlockEntity(at) instanceof BeehiveBlockEntity hive) {
			hive.emptyAllLivingFromHive(player, state, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
		}
		if (state.getBlock() instanceof BeehiveBlock nest) nest.angerNearbyBees(level, at);
	}

	/** Whether a nest hangs on any of this wood, against one of its faces. */
	private static boolean hangsOn(BlockPos nest, Set<BlockPos> wood) {
		for (Direction side : Direction.values()) if (wood.contains(nest.relative(side))) return true;
		return false;
	}

	private static void refused(ServerPlayer player) {
		player.sendOverlayMessage(Component.literal("Part of this tree, or where it would fall, is somebody else's"));
	}

	private static void addDrop(List<Drop> drops, BlockPos at, List<ItemStack> stacks) {
		if (stacks != null && !stacks.isEmpty()) drops.add(new Drop(at, stacks));
	}

	/** Where a block of the tree lies once it has dropped one block and turned. */
	static BlockPos turned(BlockPos pos, Vec3 pivot, Vec3 axis) {
		return BlockPos.containing(landing(Vec3.atCenterOf(pos).subtract(0, 1, 0), pivot, axis));
	}

	/** Where a point comes to rest: a quarter turn about the axis through the pivot. */
	static Vec3 landing(Vec3 point, Vec3 pivot, Vec3 axis) {
		Vec3 from = point.subtract(pivot);
		// Rodrigues' rotation at 90 degrees: the cosine term is nought and the sine is one.
		return pivot.add(axis.cross(from)).add(axis.scale(axis.dot(from)));
	}

	/**
	 * Whether a branch log strikes something on its way down: a block not of the tree, nor open, in a
	 * place it passes through between dropping onto the stump and lying. Looked at often enough along
	 * its arc that nothing a block wide is stepped over.
	 */
	private static boolean struck(ServerLevel level, Tree tree, BlockPos cut, Set<BlockPos> gone, BlockPos log, Vec3 pivot, Vec3 axis) {
		for (BlockPos at : arc(log, pivot, axis)) {
			if (at.equals(cut) || tree.has(at) || gone.contains(at)) continue;
			if (!level.hasChunkAt(at) || !open(level, at)) return true;
		}
		return false;
	}

	/**
	 * The places a block of the tree passes through between dropping onto the stump and lying, looked
	 * at often enough along its arc that nothing a block wide is stepped over.
	 */
	static List<BlockPos> arc(BlockPos pos, Vec3 pivot, Vec3 axis) {
		Vec3 from = Vec3.atCenterOf(pos).subtract(0, 1, 0).subtract(pivot);
		int steps = Math.max(2, (int) Math.ceil(from.length() * Math.PI / 2));
		List<BlockPos> arc = new ArrayList<>(steps);
		for (int step = 1; step < steps; step++) {
			double angle = Math.PI / 2 * step / steps;
			double cos = Math.cos(angle);
			double sin = Math.sin(angle);
			Vec3 turning = from.scale(cos).add(axis.cross(from).scale(sin)).add(axis.scale(axis.dot(from) * (1 - cos)));
			arc.add(BlockPos.containing(pivot.add(turning)));
		}
		return arc;
	}

	/** A thick trunk hanging further than this past the last place that holds it breaks there. */
	static final int OVERHANG = 3;

	/**
	 * Where the logs of a trunk thicker than one come to rest. It is one body: a round of it (the logs
	 * that stood at one height) with any of its places taken breaks right across, and each length
	 * between breaks comes down whole until any of it is held up, bridging what is lower. A log that
	 * is in none of these rests nowhere.
	 */
	private static Map<BlockPos, BlockPos> together(List<BlockPos> trunk, Map<BlockPos, BlockPos> turned, Landing landing) {
		TreeMap<Integer, List<BlockPos>> rounds = new TreeMap<>();
		for (BlockPos log : trunk) rounds.computeIfAbsent(log.getY(), y -> new ArrayList<>()).add(log);
		// How far each round could come down alone: none for one that breaks, and past reach for one over nothing.
		TreeMap<Integer, Integer> room = new TreeMap<>();
		rounds.forEach((y, round) -> {
			int least = DEEPEST + 1;
			for (BlockPos log : round) {
				BlockPos at = turned.get(log);
				if (!landing.clear(at)) return;
				int down = 0;
				while (down <= DEEPEST && landing.clear(at.below(down + 1))) down++;
				least = Math.min(least, down);
			}
			room.put(y, least);
		});
		Map<BlockPos, BlockPos> rests = new HashMap<>();
		ArrayDeque<int[]> lengths = new ArrayDeque<>();
		for (int y : room.keySet()) {
			if (!lengths.isEmpty() && lengths.getLast()[1] == y - 1) lengths.getLast()[1] = y;
			else lengths.add(new int[] {y, y});
		}
		while (!lengths.isEmpty()) {
			int[] length = lengths.poll();
			int sink = DEEPEST + 1;
			for (int y = length[0]; y <= length[1]; y++) sink = Math.min(sink, room.get(y));
			if (sink > DEEPEST) continue;
			int first = length[0];
			while (room.get(first) != sink) first++;
			int last = length[1];
			while (room.get(last) != sink) last--;
			if (first - length[0] > OVERHANG) lengths.add(new int[] {length[0], first - 1});
			else first = length[0];
			if (length[1] - last > OVERHANG) lengths.add(new int[] {last + 1, length[1]});
			else last = length[1];
			for (int y = first; y <= last; y++) for (BlockPos log : rounds.get(y)) rests.put(log, turned.get(log).below(sink));
		}
		return rests;
	}

	/**
	 * How far over each round of the trunk is drawn turning, by the height it stood at. What lies on
	 * the ground goes the whole way; what is stopped or breaks stays leaning in one piece, every round
	 * of it at the lean where the first of them met something.
	 */
	private static TreeMap<Integer, Double> leans(Set<BlockPos> trunk, Set<BlockPos> laid, Map<BlockPos, Reach> reaches) {
		TreeMap<Integer, Double> leans = new TreeMap<>();
		Set<Integer> held = new HashSet<>();
		for (BlockPos log : trunk) {
			double lean = reaches.get(log).degrees();
			leans.merge(log.getY(), lean, Math::min);
			if (lean < 90 || !laid.contains(log)) held.add(log.getY());
		}
		for (int y : leans.keySet()) if (held.contains(y) && held.contains(y - 1)) leans.put(y, Math.min(leans.get(y), leans.get(y - 1)));
		for (int y : leans.descendingKeySet()) if (held.contains(y) && held.contains(y + 1)) leans.put(y, Math.min(leans.get(y), leans.get(y + 1)));
		return leans;
	}

	/** What of the block here stops a falling tree: nothing of what it pushes aside, nor of another tree's crown. */
	private static VoxelShape solid(ServerLevel level, BlockPos at) {
		if (!level.hasChunkAt(at)) return Shapes.empty();
		BlockState there = level.getBlockState(at);
		return there.canBeReplaced() || Tree.plant(there) || leaf(there) ? Shapes.empty() : there.getCollisionShape(level, at);
	}

	/** How far in from a piece's edges it is felt for, so that one sliding past a block's face is not stopped by it. */
	private static final double GIVE = 0.1;

	/**
	 * How far a piece comes down by itself before it meets something solid. The trunk is then held
	 * together ({@link #leans}) and its crown goes no further than the trunk beside it, so on a hillside
	 * the tree is left leaning, while on level ground the trunk lies flat and only the crown under it is
	 * held where it touches.
	 */
	static Reach reach(BlockPos pos, Vec3 pivot, Vec3 away, Function<BlockPos, VoxelShape> solid) {
		Vec3 from = Vec3.atCenterOf(pos).subtract(0, 1, 0).subtract(pivot);
		if (meets(from, 0, pivot, away, solid)) return new Reach(false, 0);
		// A fifth of a block between one look and the next, so no corner is cut by more than the give.
		int steps = (int) Math.ceil((from.length() + 1) * Math.PI / 2 * 5);
		double clear = 0;
		for (int step = 1; step <= steps; step++) {
			double angle = 90.0 * step / steps;
			if (!meets(from, angle, pivot, away, solid)) {
				clear = angle;
				continue;
			}
			double met = angle;
			for (int closer = 0; closer < 5; closer++) {
				double middle = (clear + met) / 2;
				if (meets(from, middle, pivot, away, solid)) met = middle;
				else clear = middle;
			}
			return new Reach(true, clear);
		}
		return Reach.WHOLE;
	}

	/** Whether a piece whose middle stands {@code from} the pivot is in anything solid, turned this far over. */
	private static boolean meets(Vec3 from, double degrees, Vec3 pivot, Vec3 away, Function<BlockPos, VoxelShape> solid) {
		double cos = Math.cos(Math.toRadians(degrees));
		double sin = Math.sin(Math.toRadians(degrees));
		double out = from.dot(away);
		double half = 0.5 - GIVE;
		// Where its middle has got to, and how far the turned square reaches from there, up and along alike.
		Vec3 middle = pivot.add(from.x - away.x * out, from.y * cos - out * sin, from.z - away.z * out).add(away.scale(out * cos + from.y * sin));
		double reach = half * (cos + sin);
		boolean alongX = away.x != 0;
		double along = alongX ? middle.x : middle.z;
		double aside = alongX ? middle.z : middle.x;
		int way = alongX ? (int) away.x : (int) away.z;
		int side = Mth.floor(aside);
		for (int a = Mth.floor(along - reach); a <= Mth.floor(along + reach); a++) for (int y = Mth.floor(middle.y - reach); y <= Mth.floor(middle.y + reach); y++) {
			VoxelShape shape = solid.apply(alongX ? new BlockPos(a, y, side) : new BlockPos(side, y, a));
			if (shape.isEmpty()) continue;
			for (AABB box : shape.toAabbs()) {
				double least = (alongX ? box.minZ : box.minX) + side;
				double most = (alongX ? box.maxZ : box.maxX) + side;
				if (aside + half <= least || aside - half >= most) continue;
				double boxHalf = (alongX ? box.getXsize() : box.getZsize()) / 2;
				double boxTall = box.getYsize() / 2;
				double dx = (along - a - (alongX ? box.minX : box.minZ) - boxHalf) * way;
				double dy = middle.y - y - box.minY - boxTall;
				// Two flat shapes are apart only if they are apart along an edge of one or the other.
				if (Math.abs(dx) < reach + boxHalf && Math.abs(dy) < reach + boxTall
						&& Math.abs(dx * cos - dy * sin) < half + boxHalf * cos + boxTall * sin
						&& Math.abs(dx * sin + dy * cos) < half + boxHalf * sin + boxTall * cos) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * The leaves of other trees the fall breaks: each it sweeps through on the way down by a one in
	 * {@value #SWEPT_BREAKS} chance, each where something of it comes to rest, its own landing place or
	 * one taken that it broke against, by one in {@value #LANDED_ON_BREAKS}. Only natural leaves, never
	 * one somebody placed, and only where the player's work rights reach; never a log, which would
	 * leave the tree it holds up hanging in the air.
	 */
	private static List<BlockPos> bruised(ServerLevel level, ServerPlayer player, Tree tree,
			List<Map.Entry<BlockPos, BlockState>> blocks, Map<BlockPos, BlockPos> turned, List<Lay> lays, List<Drop> drops,
			Vec3 pivot, Vec3 axis) {
		Set<BlockPos> landedOn = new HashSet<>();
		for (Map.Entry<BlockPos, BlockState> block : blocks) landedOn.add(turned.get(block.getKey()));
		for (Lay lay : lays) landedOn.add(lay.at());
		for (Drop drop : drops) landedOn.add(drop.at());
		Set<BlockPos> swept = new HashSet<>();
		for (Map.Entry<BlockPos, BlockState> block : blocks) swept.addAll(arc(block.getKey(), pivot, axis));
		swept.removeAll(landedOn);
		List<BlockPos> bruised = new ArrayList<>();
		for (BlockPos at : landedOn) if (bruises(level, player, tree, at, LANDED_ON_BREAKS)) bruised.add(at);
		for (BlockPos at : swept) if (bruises(level, player, tree, at, SWEPT_BREAKS)) bruised.add(at);
		return bruised;
	}

	private static boolean bruises(ServerLevel level, ServerPlayer player, Tree tree, BlockPos at, int odds) {
		if (tree.has(at) || !level.hasChunkAt(at)) return false;
		BlockState there = level.getBlockState(at);
		return breakable(there) && level.getRandom().nextInt(odds) == 0 && mayBreak(level, player, at, there);
	}

	/** A natural leaf of some other tree, which the fall may break. */
	private static boolean breakable(BlockState state) {
		return leaf(state) && !state.getValue(LeavesBlock.PERSISTENT);
	}

	/** The branch logs still joined to a landed trunk log through landed logs, as they grew: anything else hangs off a broken one. */
	private static Set<BlockPos> joined(Set<BlockPos> trunk, Set<BlockPos> branches) {
		Set<BlockPos> joined = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(trunk);
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
				BlockPos next = at.offset(dx, dy, dz);
				if (branches.contains(next) && joined.add(next)) queue.add(next);
			}
		}
		return joined;
	}

	/** A log as it lies once the quarter turn has carried it: upright lies along the fall, along the fall stands up. */
	static BlockState turnedLog(BlockState state, Direction.Axis lying) {
		if (!state.hasProperty(BlockStateProperties.AXIS)) return state;
		Direction.Axis grew = state.getValue(BlockStateProperties.AXIS);
		if (grew == Direction.Axis.Y) return state.setValue(BlockStateProperties.AXIS, lying);
		if (grew == lying) return state.setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
		return state;
	}

	/**
	 * A leaf stair as it lies once the quarter turn has carried it: the stair whose step fills the
	 * eighths of a block the turned one fills. The drawing turns the stair with the tree, so this is
	 * what keeps the crown the shape it fell as when the drawing gives way to blocks. A stair can
	 * only stand on a half of the block, top or bottom, so a step turned onto its side (one running
	 * along the turn's axis) has no stair of its own, and lies as the stair it differs from by the
	 * fewest eighths. Anything else lies as it stood.
	 */
	static BlockState turned(BlockState state, Vec3 axis) {
		if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) || !state.hasProperty(BlockStateProperties.HALF)
				|| !state.hasProperty(BlockStateProperties.STAIRS_SHAPE)) {
			return state;
		}
		int wanted = 0;
		int filled = eighths(state);
		for (int i = 0; i < 8; i++) {
			if ((filled & 1 << i) == 0) continue;
			Vec3 from = eighth(i);
			wanted |= 1 << eighthAt(axis.cross(from).add(axis.scale(axis.dot(from))));
		}
		BlockState best = state;
		int bestMiss = Integer.MAX_VALUE;
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (Half half : Half.values()) {
				for (StairsShape shape : StairsShape.values()) {
					BlockState candidate = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
						.setValue(BlockStateProperties.HALF, half).setValue(BlockStateProperties.STAIRS_SHAPE, shape);
					int miss = Integer.bitCount(eighths(candidate) ^ wanted);
					if (miss < bestMiss) {
						best = candidate;
						bestMiss = miss;
					}
				}
			}
		}
		return best;
	}

	/** Which eighths of its block a stair fills, one bit each, read off vanilla's own stair of the same properties. */
	private static int eighths(BlockState stairs) {
		VoxelShape shape = Blocks.OAK_STAIRS.defaultBlockState()
			.setValue(BlockStateProperties.HORIZONTAL_FACING, stairs.getValue(BlockStateProperties.HORIZONTAL_FACING))
			.setValue(BlockStateProperties.HALF, stairs.getValue(BlockStateProperties.HALF))
			.setValue(BlockStateProperties.STAIRS_SHAPE, stairs.getValue(BlockStateProperties.STAIRS_SHAPE))
			.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		int filled = 0;
		for (int i = 0; i < 8; i++) {
			Vec3 middle = eighth(i).add(0.5, 0.5, 0.5);
			for (AABB box : shape.toAabbs()) {
				if (box.contains(middle)) {
					filled |= 1 << i;
					break;
				}
			}
		}
		return filled;
	}

	/** The middle of an eighth of a block, from the block's middle. */
	private static Vec3 eighth(int i) {
		return new Vec3((i & 1) == 0 ? -0.25 : 0.25, (i & 2) == 0 ? -0.25 : 0.25, (i & 4) == 0 ? -0.25 : 0.25);
	}

	private static int eighthAt(Vec3 from) {
		return (from.x > 0 ? 1 : 0) | (from.y > 0 ? 2 : 0) | (from.z > 0 ? 4 : 0);
	}

	/**
	 * Which way the tree would fall by itself, and how strongly: how many blocks its middle of weight
	 * stands from the middle of its trunk. One block of it counts for as much as the push of the
	 * cut, so an even tree falls away from whoever cut it, and one leaning further than that, back
	 * over them.
	 */
	static Vec3 lean(Tree tree, BlockPos cut) {
		Vec3 foot = Vec3.ZERO;
		Set<BlockPos> trunk = trunk(tree, cut);
		int feet = 0;
		for (BlockPos log : trunk) {
			if (log.getY() != cut.getY() + 1) continue;
			foot = foot.add(log.getX(), 0, log.getZ());
			feet++;
		}
		if (feet == 0) return Vec3.ZERO;
		double weight = tree.weight();
		double x = 0;
		double z = 0;
		for (BlockPos log : tree.logs.keySet()) {
			x += log.getX() - foot.x / feet;
			z += log.getZ() - foot.z / feet;
		}
		for (BlockPos leaf : tree.leaves.keySet()) {
			x += Tree.LEAF_WEIGHS * (leaf.getX() - foot.x / feet);
			z += Tree.LEAF_WEIGHS * (leaf.getZ() - foot.z / feet);
		}
		return new Vec3(x / weight, 0, z / weight);
	}

	/** How far along {@code toward} a position is from the cut, in blocks. */
	private static int along(BlockPos pos, BlockPos cut, Direction toward) {
		return (pos.getX() - cut.getX()) * toward.getStepX() + (pos.getZ() - cut.getZ()) * toward.getStepZ();
	}

	/** The value at the nearest key, the nearer the stump on a tie; nought for none. */
	private static int nearest(TreeMap<Integer, Integer> sinks, int along) {
		Map.Entry<Integer, Integer> below = sinks.floorEntry(along);
		Map.Entry<Integer, Integer> above = sinks.ceilingEntry(along);
		if (below == null && above == null) return 0;
		if (below == null) return above.getValue();
		if (above == null) return below.getValue();
		return along - below.getKey() <= above.getKey() - along ? below.getValue() : above.getValue();
	}

	/** The logs of the tree still standing in the cut's own layer, among the eight blocks round it. */
	static List<BlockPos> uncut(Tree tree, BlockPos cut) {
		List<BlockPos> uncut = new ArrayList<>();
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			BlockPos next = cut.offset(dx, 0, dz);
			if (tree.logs.containsKey(next)) uncut.add(next);
		}
		return uncut;
	}

	/**
	 * The trunk: the cut's column, and every column beside it carrying logs straight up from just above
	 * the cut (two at least, so a branch stepping out there is not taken for one), each from just above
	 * the cut for as long as its logs run. Every other log is a branch.
	 */
	static Set<BlockPos> trunk(Tree tree, BlockPos cut) {
		Set<BlockPos> trunk = new HashSet<>();
		BlockPos over = cut.above();
		List<BlockPos> feet = new ArrayList<>();
		feet.add(over);
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
			BlockPos foot = over.offset(dx, 0, dz);
			if ((dx != 0 || dz != 0) && tree.logs.containsKey(foot) && tree.logs.containsKey(foot.above())) feet.add(foot);
		}
		for (BlockPos foot : feet) {
			for (BlockPos at = foot; tree.logs.containsKey(at); at = at.above()) trunk.add(at);
		}
		return trunk;
	}

	/** Where things come to rest as the tree lands: the world as it will be once the tree has gone, less what has already landed. */
	private static final class Landing {
		private final ServerLevel level;
		private final Tree tree;
		private final BlockPos cut;
		/** What stands there now and will be gone by then: its cobwebs, and the trees it smashes. */
		private final Set<BlockPos> gone;
		private final Set<BlockPos> taken = new HashSet<>();

		Landing(ServerLevel level, Tree tree, BlockPos cut, Set<BlockPos> gone) {
			this.level = level;
			this.tree = tree;
			this.cut = cut;
			this.gone = gone;
		}

		/** Whether something may come to rest here: open now, or the tree's own place, and not landed in. */
		boolean clear(BlockPos at) {
			if (taken.contains(at) || level.isOutsideBuildHeight(at) || !level.hasChunkAt(at)) return false;
			return tree.has(at) || at.equals(cut) || gone.contains(at) || open(level, at);
		}

		void claim(BlockPos at) {
			taken.add(at);
		}

		void release(BlockPos at) {
			taken.remove(at);
		}

		/** Straight down from {@code at} to whatever holds it up; null if {@code at} is taken, or nothing does within reach. */
		BlockPos settle(BlockPos at) {
			if (!clear(at)) return null;
			BlockPos rest = at;
			for (int fallen = 0; fallen < DEEPEST; fallen++) {
				if (!clear(rest.below())) return rest;
				rest = rest.below();
			}
			return clear(rest.below()) ? null : rest;
		}
	}

	/** Whether a fallen block may be set down here: open air, something a placed block would push aside, or a plant it crushes, but no water. */
	static boolean open(ServerLevel level, BlockPos at) {
		BlockState there = level.getBlockState(at);
		return (there.canBeReplaced() || Tree.plant(there)) && there.getFluidState().isEmpty();
	}

	/** A drop that would land inside the ground or a wall is set on top of it instead, if it can be. */
	private static BlockPos standing(ServerLevel level, BlockPos at) {
		BlockPos.MutableBlockPos up = at.mutable();
		for (int i = 0; i < 8; i++) {
			if (!level.hasChunkAt(up)) break;
			if (level.getBlockState(up).getCollisionShape(level, up).isEmpty()) return up.immutable();
			up.move(0, 1, 0);
		}
		return at;
	}

	/** Whether glue, a claim or anything else registered with Pandorical's work rights says no. */
	private static boolean mayBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
		return PandoricalApi.workRights().mayBreak(level, player.getUUID(), pos, state);
	}

	/** Whether anybody near enough to see it would see it fall, rather than stand still and vanish. */
	private static boolean watched(ServerLevel level, Vec3 at) {
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(at) <= WATCHED_FROM * WATCHED_FROM && PandoricalApi.displaySpins().canSpin(player)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A block display for every block of the tree the standing tree shows a face of
	 * ({@link #shows}). The deep middle of a crown draws nothing in the world, so it is not drawn
	 * falling either, which in a big oak is most of its leaves.
	 */
	private static List<Display.BlockDisplay> draw(ServerLevel level, Tree tree, List<Map.Entry<BlockPos, BlockState>> blocks,
			BlockPos cut) {
		// Lit as the open air over the tree is, held for the fall: a display takes its light from
		// where it stands, which for a log is the log it replaced, dark until the light catches up.
		BlockPos over = cut.above(tree.height + 1);
		Brightness light = new Brightness(level.getBrightness(LightLayer.BLOCK, over), level.getBrightness(LightLayer.SKY, over));
		List<Display.BlockDisplay> drawing = new ArrayList<>();
		for (Map.Entry<BlockPos, BlockState> block : blocks) {
			if (!shows(tree, cut, block.getKey())) continue;
			Display.BlockDisplay display = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
			display.setPos(block.getKey().getX(), block.getKey().getY(), block.getKey().getZ());
			display.setBlockState(block.getValue());
			display.setBrightnessOverride(light);
			display.setViewRange(viewRange(tree));
			display.addTag(FALLING_TAG);
			drawing.add(display);
		}
		for (Display.BlockDisplay display : drawing) {
			DRAWN.add(display.getUUID());
			level.addFreshEntity(display);
		}
		return drawing;
	}

	/**
	 * How far off, in a display's own unit of 64 blocks, its piece is drawn. A client draws a display
	 * only so far from where the display stands, which is where its block stood, not where its
	 * drawing has got to; at vanilla's one, a player the fall counts as watching saw the pieces
	 * further from them vanish, and nothing of it from past 64 blocks. So: as far as anybody counted
	 * as watching it, and the height of the tree again, which is the furthest a piece is carried.
	 */
	static float viewRange(Tree tree) {
		return (float) ((WATCHED_FROM + tree.height) / 64.0);
	}

	/**
	 * Whether the standing tree draws any face of this block, so the falling one must too. A face is
	 * hidden only by what hides it in the world: an opaque block of the tree against it, or, between
	 * two leaves, the far leaf being walled in, which is Pandorical's buried-leaf culling, the culling
	 * this mod asks every client for. Leaves are see-through, so a block merely surrounded by the tree
	 * is not hidden: the trunk through the crown and the leaves just under its surface are both seen.
	 */
	static boolean shows(Tree tree, BlockPos cut, BlockPos pos) {
		boolean leaf = leaf(tree.leaves.get(pos));
		for (Direction side : Direction.values()) {
			BlockPos next = pos.relative(side);
			BlockState there = next.equals(cut) ? null : state(tree, next);
			if (there == null) return true;
			if (there.isSolidRender()) continue;
			if (leaf && leaf(there) && walledIn(tree, cut, next)) continue;
			return true;
		}
		return false;
	}

	/** A leaf of the tree with leaves or opaque blocks of it on all six sides. */
	private static boolean walledIn(Tree tree, BlockPos cut, BlockPos pos) {
		for (Direction side : Direction.values()) {
			BlockPos next = pos.relative(side);
			BlockState there = next.equals(cut) ? null : state(tree, next);
			if (there == null || !(leaf(there) || there.isSolidRender())) return false;
		}
		return true;
	}

	/** The block of the tree at a place, or null if the tree has none there. */
	private static BlockState state(Tree tree, BlockPos pos) {
		BlockState log = tree.logs.get(pos);
		if (log != null) return log;
		BlockState leaf = tree.leaves.get(pos);
		return leaf != null ? leaf : tree.nests.get(pos);
	}

	/** Ticks a block takes to settle this far, about as long as falling it would take; nought for none. */
	private static int settleTicks(int blocks) {
		return blocks <= 0 ? 0 : Math.clamp(Math.round(5 * Math.sqrt(blocks)), 3, 20);
	}

	/** Lowered this far below where it stood, gliding there over {@code ticks}. */
	private static void lower(Display.BlockDisplay display, float by, int ticks) {
		display.setTransformationInterpolationDelay(0);
		display.setTransformationInterpolationDuration(ticks);
		display.setTransformation(new Transformation(new Vector3f(0, -by, 0), null, null, null));
	}

	private static void tick(MinecraftServer server) {
		if (!STRAYS.isEmpty()) {
			for (Display.BlockDisplay stray : STRAYS) stray.discard();
			STRAYS.clear();
		}
		if (FALLING.isEmpty()) return;
		long now = server.getTickCount();
		Iterator<Fall> falls = FALLING.iterator();
		while (falls.hasNext()) {
			Fall fall = falls.next();
			if (fall.landsAt <= now) {
				falls.remove();
				landQuietly(fall);
				continue;
			}
			try {
				advance(fall, now);
			} catch (RuntimeException error) {
				// Drawn wrong is no reason to lose the tree: it lands now instead.
				falls.remove();
				LOGGER.error("[{}] Drawing a felled tree's fall failed", Main.MOD_ID, error);
				landQuietly(fall);
			}
		}
	}

	/** Tells the clients the next step of the fall, as its tick comes: the drop, the turn, the settling. */
	private static void advance(Fall fall, long now) {
		if (fall.stage == Stage.SHOWN && fall.dropsAt <= now) {
			for (Piece piece : fall.drawing) if (piece.falls().drops()) lower(piece.display(), 1, DROP);
			fall.creak.begin(fall.level, fall.cut);
			lastCreak = fall.creak;
			fall.stage = Stage.DROPPING;
		}
		if (fall.stage == Stage.DROPPING && fall.turnsAt <= now) {
			for (Piece piece : fall.drawing) {
				// As fast as the rest of the tree, and to a whole number of ticks, so it is held just where it meets something.
				int ticks = (int) Math.ceil(piece.falls().degrees() * fall.turnTicks / 90);
				if (ticks > 0) PandoricalApi.displaySpins().spin(piece.display(), piece.about(), fall.axis, (float) (piece.falls().degrees() / ticks), ticks);
			}
			fall.stage = Stage.TURNING;
		}
		if (fall.stage == Stage.TURNING && fall.settlesAt <= now) {
			for (Piece piece : fall.drawing) {
				if (piece.settle() > 0) lower(piece.display(), 1 + piece.settle(), settleTicks(piece.settle()));
			}
			fall.stage = Stage.SETTLING;
		}
		while (fall.snapped < fall.creak.snaps() && fall.turnsAt + fall.creak.snapAt(fall.snapped) * fall.turnTicks <= now) {
			fall.creak.snap(fall.level, fall.cut, fall.sound);
			fall.snapped++;
		}
		for (Smash smash : fall.smashes) if (fall.turnsAt + smash.at <= now) smash(fall, smash);
		if (fall.landsAt - fall.crash.end().lead <= now) crash(fall);
	}

	/** A smaller tree goes down as the fall reaches it: what of it still stands as it was found breaks, and drops. */
	private static void smash(Fall fall, Smash smash) {
		if (smash.done) return;
		smash.done = true;
		ServerLevel level = fall.level;
		ServerPlayer chopper = level.getServer().getPlayerList().getPlayer(fall.chopper);
		int leaves = 0;
		for (Map.Entry<BlockPos, BlockState> block : smash.blocks.entrySet()) {
			BlockPos at = block.getKey();
			if (!level.hasChunkAt(at)) continue;
			BlockState there = level.getBlockState(at);
			if (!there.is(block.getValue().getBlock())) continue;
			if (chopper != null) disturb(level, chopper, at, there);
			// Every log bursts, and one leaf in four: a whole crown of bursts is more than a client needs telling.
			if (!leaf(there) || leaves++ % 4 == 0) {
				level.destroyBlock(at, fall.dropping, chopper);
				continue;
			}
			if (fall.dropping) Block.dropResources(there, level, at);
			level.setBlock(at, there.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		}
	}

	/** Every tree still in the air comes down now. Never throws: it runs as the server stops. */
	private static void landAll() {
		List<Fall> falls = new ArrayList<>(FALLING);
		FALLING.clear();
		for (Fall fall : falls) landQuietly(fall);
	}

	private static void landQuietly(Fall fall) {
		try {
			land(fall);
		} catch (RuntimeException error) {
			LOGGER.error("[{}] Landing a felled tree failed", Main.MOD_ID, error);
		}
	}

	/** Whoever stands where the trunk comes down is hurt and left under it, or stepped out from under it where trees do no harm. */
	private static void land(Fall fall) {
		for (Smash smash : fall.smashes) smash(fall, smash);
		if (hurts.get(fall.level.getServer()) && fall.level.getServer().isRunning()) {
			hurt(fall);
			setDown(fall);
			return;
		}
		AABB lies = null;
		for (Lay lay : fall.lays) lies = lies == null ? new AABB(lay.at()) : lies.minmax(new AABB(lay.at()));
		if (lies == null) setDown(fall);
		else PandoricalApi.landing().makeRoom(fall.level, lies, () -> setDown(fall));
	}

	/** One blow each, the hardest that reaches them, dealt by whoever cut the tree unless it is them it lands on. */
	private static void hurt(Fall fall) {
		if (fall.blows.isEmpty()) return;
		AABB under = null;
		Map<BlockPos, Integer> fell = new HashMap<>();
		for (Blow blow : fall.blows) {
			under = under == null ? new AABB(blow.at()) : under.minmax(new AABB(blow.at()));
			fell.merge(blow.at(), blow.fell(), Math::max);
		}
		ServerPlayer chopper = fall.level.getServer().getPlayerList().getPlayer(fall.chopper);
		for (LivingEntity struck : fall.level.getEntitiesOfClass(LivingEntity.class, under)) {
			int most = 0;
			for (BlockPos at : BlockPos.betweenClosed(struck.getBoundingBox().deflate(0.05))) most = Math.max(most, fell.getOrDefault(at, 0));
			if (most < 2) continue;
			struck.hurtServer(fall.level, fall.level.damageSources().source(DamageTypes.FALLING_BLOCK, struck == chopper ? null : chopper),
				Math.min(HURT_MOST, HURT_A_BLOCK * (most - 1)));
		}
	}

	/** Heard once: its first branches a moment before the trunk is down. */
	private static void crash(Fall fall) {
		if (fall.heard) return;
		fall.heard = true;
		lastCrash = fall.crash;
		fall.crash.sound(fall.level, fall.middle, fall.spread, fall.sound);
	}

	private static void setDown(Fall fall) {
		for (Piece piece : fall.drawing) {
			DRAWN.remove(piece.display().getUUID());
			piece.display().discard();
		}
		ServerLevel level = fall.level;
		// The wood first, so each leaf is judged by what lies beside it once everything has landed.
		List<Lay> leaves = new ArrayList<>();
		for (Lay lay : fall.lays) {
			if (!leaf(lay.state())) set(level, lay, lay.state());
			else if (level.hasChunkAt(lay.at()) && open(level, lay.at())) leaves.add(lay);
			else popAll(level, lay);
		}
		// Each leaf set down at the distance decay will read it at, so the crown lies as whole as it
		// stood and stays as long as its wood does; one out of decay's reach breaks now, rather than
		// lie a moment and decay.
		Map<BlockPos, Integer> reach = reach(level, leaves);
		for (Lay lay : leaves) {
			Integer distance = reach.get(lay.at());
			if (distance == null) popAll(level, lay);
			else set(level, lay, lay.state().trySetValue(LeavesBlock.DISTANCE, distance));
		}
		for (Drop drop : fall.drops) {
			BlockPos at = standing(level, drop.at());
			for (ItemStack stack : drop.stacks()) Block.popResource(level, at, stack);
		}
		// Unless the leaf the fall broke against was taken or set down by somebody in the meantime.
		for (BlockPos at : fall.bruised) {
			if (level.hasChunkAt(at) && breakable(level.getBlockState(at))) level.destroyBlock(at, true);
		}
		Vec3 middle = fall.middle;
		Vec3 spread = fall.spread;
		crash(fall);
		// One call, so one packet to each player, however long the trunk lies.
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, fall.sound), middle.x, middle.y, middle.z,
			fall.crash.dust(), spread.x, spread.y, spread.z, 0.1);
		// Splinters where it busts up, at no more places than a client wants telling of.
		for (int i = 0; i < fall.busts.size(); i += 1 + fall.busts.size() / 16) {
			Vec3 at = Vec3.atCenterOf(fall.busts.get(i));
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, fall.sound), at.x, at.y, at.z, 24, 0.4, 0.4, 0.4, 0.15);
		}
	}

	/** Sets a landed block down, or drops what it would have given if its place was taken while it fell. */
	private static void set(ServerLevel level, Lay lay, BlockState state) {
		if (level.hasChunkAt(lay.at()) && open(level, lay.at())) {
			if (!level.getBlockState(lay.at()).isAir()) level.destroyBlock(lay.at(), true);
			level.setBlock(lay.at(), state, Block.UPDATE_ALL);
		} else {
			popAll(level, lay);
		}
	}

	private static boolean leaf(BlockState state) {
		return state != null && state.getBlock() instanceof LeavesBlock;
	}

	/**
	 * How far each landed leaf is from wood that holds it, counted out through the landed leaves as
	 * decay counts it: wood of its own kind against a face is one, and each kin leaf after adds one.
	 * A leaf beyond decay's reach has no entry.
	 */
	private static Map<BlockPos, Integer> reach(ServerLevel level, List<Lay> leaves) {
		Map<BlockPos, BlockState> landed = new HashMap<>();
		for (Lay lay : leaves) landed.put(lay.at(), lay.state());
		Map<BlockPos, Integer> reach = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (Lay lay : leaves) {
			for (Direction side : Direction.values()) {
				BlockPos next = lay.at().relative(side);
				if (landed.containsKey(next) || !level.hasChunkAt(next)) continue;
				BlockState there = level.getBlockState(next);
				if (there.is(BlockTags.PREVENTS_NEARBY_LEAF_DECAY) && LeafKinship.keeps(lay.state(), there)) {
					reach.put(lay.at(), 1);
					queue.add(lay.at());
					break;
				}
			}
		}
		while (!queue.isEmpty()) {
			BlockPos at = queue.poll();
			int distance = reach.get(at);
			if (distance + 1 >= LeavesBlock.DECAY_DISTANCE) continue;
			for (Direction side : Direction.values()) {
				BlockPos next = at.relative(side);
				BlockState other = landed.get(next);
				if (other == null || reach.containsKey(next) || !LeafKinship.keeps(other, landed.get(at))) continue;
				reach.put(next, distance + 1);
				queue.add(next);
			}
		}
		return reach;
	}

	private static void popAll(ServerLevel level, Lay lay) {
		for (ItemStack stack : lay.stacks()) Block.popResource(level, standing(level, lay.at()), stack);
	}

	/** For tests: what the last tree down sounded like. */
	public static volatile Crash lastCrash;
	/** What the last tree to start falling was heard to do, for a test to ask. */
	public static volatile Creak lastCreak;

	/** For tests: the trees in the air now. */
	public static int falling() {
		return FALLING.size();
	}
}
