package justfatlard.better_trees.felling;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The sound of a tree landing: louder, deeper and heard from further off the more it weighs and the
 * more it breaks, its own wood and what it came down on alike.
 *
 * @param volume past one the game plays nothing louder, only further: sixteen blocks for each whole one
 * @param thud   whether it is heavy enough to shake the ground
 * @param cracks how many pieces of wood are heard breaking besides
 */
public record Crash(float volume, float pitch, boolean thud, int cracks) {
	/** A birch weighs about 15, a dark oak 50, and a giant jungle tree some hundreds. */
	private static final double SHAKES_THE_GROUND = 40;

	static Crash of(double weight, double broken) {
		double force = Math.sqrt(weight + 2 * broken);
		return new Crash((float) Math.clamp(0.2 * force, 0.5, 6), (float) Math.clamp(1.1 - 0.05 * force, 0.5, 1),
			weight + broken >= SHAKES_THE_GROUND, (int) Math.clamp(broken / 4, 0, 6));
	}

	void sound(ServerLevel level, Vec3 middle, Vec3 spread, BlockState wood) {
		Holder<SoundEvent> breaking = wood.getSounds(level).breakSound().orElse(null);
		if (thud) level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.BLOCKS, volume * 0.7F, pitch);
		if (breaking == null) return;
		level.playSound(null, middle.x, middle.y, middle.z, breaking, SoundSource.BLOCKS, volume, pitch * 0.8F);
		RandomSource random = level.getRandom();
		for (int i = 0; i < cracks; i++) {
			level.playSound(null, middle.x + spread.x * (random.nextDouble() * 2 - 1), middle.y, middle.z + spread.z * (random.nextDouble() * 2 - 1),
				breaking, SoundSource.BLOCKS, Math.min(volume, 2), 0.7F + 0.4F * random.nextFloat());
		}
	}

	/** How many flecks of wood fly up. */
	int dust() {
		return Math.clamp(Math.round(40 * volume), 30, 200);
	}
}
