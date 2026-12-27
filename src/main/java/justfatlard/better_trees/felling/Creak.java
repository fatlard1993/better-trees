package justfatlard.better_trees.felling;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The sound of a tree going over: how its wood gives, by its size, and then its trunk creaking for as
 * long as the fall takes, so longer and deeper the taller it is.
 *
 * @param volume how loud, up to one
 * @param reach  how many blocks off it is heard
 * @param pitch  what draws the creak out: composed sounds go lower than the game's own half
 * @param snaps  how many times the wood is heard giving as it goes
 */
public record Creak(Start start, float volume, double reach, float pitch, float depth, int snaps) {
	/** How the wood gives, for trees that weigh less than {@code under}: a birch weighs about 15, a dark oak 50, a giant some hundreds. */
	public enum Start {
		SNAPS(25, null, 1), TEARS(45, "start_tear", 0.85F), CRACKS(150, "start_crack", 0.85F), GROANS(Double.MAX_VALUE, "start_groan", 0.8F);

		private final double under;
		private final Holder<SoundEvent> sound;
		/** The share of the fall left for the creak once this has begun it. */
		private final float left;

		Start(double under, String sound, float left) {
			this.under = under;
			this.sound = sound == null ? null : Heard.composed(sound);
			this.left = left;
		}

		static Start of(double weight) {
			for (Start start : values()) if (weight < start.under) return start;
			return GROANS;
		}
	}

	private static final Holder<SoundEvent> CREAK = Heard.composed("creak");
	/** The same, swelling in behind what began it. */
	private static final Holder<SoundEvent> CREAK_AFTER = Heard.composed("creak_after");
	/** How long the composed creak lasts at a pitch of one. */
	private static final float CREAK_TICKS = 22;

	static Creak of(double weight, int fallTicks, Crash crash) {
		Start start = Start.of(weight);
		return new Creak(start, 0.625F * Math.clamp(crash.volume(), 1, 1.5F), Heard.GAME_REACH * Math.clamp(crash.volume(), 1, 4),
			Math.clamp(CREAK_TICKS / (fallTicks * start.left), 0.4F, 1.2F), 0.6F + 0.4F * crash.pitch(),
			start == Start.SNAPS ? Math.clamp(fallTicks / 8, 2, 5) : 0);
	}

	void begin(ServerLevel level, Vec3 cut) {
		if (start.sound != null) Heard.play(level, cut, start.sound, volume, reach, depth);
		Heard.play(level, cut, start.sound == null ? CREAK : CREAK_AFTER, volume, reach, pitch);
	}

	/** The part of the fall gone by when each snap comes: close together at first, as the hinge gives. */
	float snapAt(int snap) {
		return 0.8F * (snap * snap) / (snaps * snaps);
	}

	void snap(ServerLevel level, Vec3 cut, BlockState wood) {
		wood.getSounds(level).breakSound().ifPresent(breaking ->
			Heard.play(level, cut, breaking, 0.6F * volume, reach, 1.1F + 0.5F * level.getRandom().nextFloat()));
	}
}
