package justfatlard.better_trees.felling;

import justfatlard.better_trees.Main;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Plays a sound that carries further than the game's sixteen blocks without the quiet parts of it growing as loud as the rest. */
public final class Heard {
	private Heard() {}

	/** As far as the game carries a sound of volume one or less. */
	static final double GAME_REACH = 16;

	/** Composed on a Pandorical client: assets/better-trees-justfatlard/composed/{@code name}.json. */
	static Holder<SoundEvent> composed(String name) {
		return Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Main.MOD_ID, name)));
	}

	/**
	 * Fading to nothing at {@code reach} blocks. The game's own way is a volume past one, which holds
	 * each layer of a composed sound to one on its own and so flattens them all; instead each player is
	 * sent it from the same direction, as much nearer as brings {@code reach} within the game's own.
	 */
	static void play(ServerLevel level, Vec3 at, Holder<SoundEvent> sound, float volume, double reach, float pitch) {
		long seed = level.getRandom().nextLong();
		for (ServerPlayer player : level.players()) {
			Vec3 ear = player.getEyePosition();
			if (ear.distanceTo(at) >= reach) continue;
			Vec3 from = nearer(ear, at, reach);
			player.connection.send(new ClientboundSoundPacket(sound, SoundSource.BLOCKS, from.x, from.y, from.z, Math.min(volume, 1), pitch, seed));
		}
	}

	/** Where along the way to {@code at} it is heard from, so that {@code reach} blocks off falls just out of hearing. */
	public static Vec3 nearer(Vec3 ear, Vec3 at, double reach) {
		return ear.lerp(at, Math.min(1, GAME_REACH / reach));
	}
}
