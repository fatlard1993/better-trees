package justfatlard.better_trees.felling;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A smaller tree in the way of a falling one, which goes down when the fall reaches it. */
final class Smash {
	/** Every block of it, its foot too, as it stood. */
	final Map<BlockPos, BlockState> blocks;
	final double weight;
	/** Ticks into the turn that it is first touched. */
	int at;
	boolean done;

	Smash(Map<BlockPos, BlockState> blocks, double weight, int at) {
		this.blocks = blocks;
		this.weight = weight;
		this.at = at;
	}
}
