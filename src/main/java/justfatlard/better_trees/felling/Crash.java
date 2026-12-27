package justfatlard.better_trees.felling;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The sound of a tree landing: what it came down on says which, and it is louder, deeper and heard from
 * further off the more it weighs and the more it breaks, its own wood and what it came down on alike.
 *
 * @param volume its size: how loud it is, and past one how far off it is heard, sixteen blocks for each whole one
 * @param thud   whether it is heavy enough to shake the ground
 * @param cracks how many pieces of wood are heard breaking besides, on hard ground
 */
public record Crash(End end, float volume, float pitch, boolean thud, int cracks) {
	/** What is heard, and how many ticks of it come before the trunk hits. */
	public enum End {
		/** Wood on stone or on wood: a crash, and pieces of it cracking. */
		CRASH("thud", 0),
		/** A small tree on soft ground: its branches, then its trunk, then leaves settling. */
		BRANCHES("land_branches", 7),
		/** A heavy one on soft ground: one deep blow and a small bounce. */
		TRUNK("land_trunk", 2),
		/** Through another tree, or broken up by what it struck: splintering, and bits coming down after. */
		SPLINTERS("land_splinters", 2);

		private final Holder<SoundEvent> sound;
		final int lead;

		End(String sound, int lead) {
			this.sound = Heard.composed(sound);
			this.lead = lead;
		}
	}

	/** A birch weighs about 15, a dark oak 50, and a giant jungle tree some hundreds. */
	private static final double SHAKES_THE_GROUND = 40;
	/** One that loses this share of its weight in landing has broken up. */
	private static final double BROKEN_UP = 0.3;

	/** @param smashed whether another tree came down under it; {@code hard} whether what it lies on is stone or wood rather than earth */
	static Crash of(double weight, double broken, boolean smashed, boolean hard) {
		double force = Math.sqrt(weight + 2 * broken);
		boolean thud = weight + broken >= SHAKES_THE_GROUND;
		End end = smashed || broken >= BROKEN_UP * weight ? End.SPLINTERS : hard ? End.CRASH : thud ? End.TRUNK : End.BRANCHES;
		return new Crash(end, (float) Math.clamp(0.2 * force, 0.5, 6), (float) Math.clamp(1.1 - 0.05 * force, 0.5, 1),
			thud, (int) Math.clamp(broken / 4, 0, 6));
	}

	double reach() {
		return Heard.GAME_REACH * Math.max(1, volume);
	}

	void sound(ServerLevel level, Vec3 middle, Vec3 spread, BlockState wood) {
		if (end != End.CRASH) {
			Heard.play(level, middle, end.sound, Math.min(1, 0.46F * volume), reach(), pitch);
			return;
		}
		float loud = Math.min(1, 0.625F * volume);
		if (thud) Heard.play(level, middle, end.sound, loud, reach(), pitch);
		Holder<SoundEvent> breaking = wood.getSounds(level).breakSound().orElse(null);
		if (breaking == null) return;
		Heard.play(level, middle, breaking, loud, reach(), pitch * 0.8F);
		RandomSource random = level.getRandom();
		for (int i = 0; i < cracks; i++) {
			Vec3 at = middle.add(spread.x * (random.nextDouble() * 2 - 1), 0, spread.z * (random.nextDouble() * 2 - 1));
			Heard.play(level, at, breaking, loud, reach(), 0.7F + 0.4F * random.nextFloat());
		}
	}

	/** How many flecks of wood fly up. */
	int dust() {
		return Math.clamp(Math.round(40 * volume), 30, 200);
	}
}
