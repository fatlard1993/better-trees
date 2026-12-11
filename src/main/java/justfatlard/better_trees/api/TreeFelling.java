package justfatlard.better_trees.api;

import justfatlard.better_trees.felling.Felling;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * For other mods that break more than one block at a swing, so a tree is never brought down twice: whether
 * Better Trees will fell the tree when this player chops this block with what is in their hand.
 *
 * <p>True when the block is an upright log (not one on its side: a fallen trunk or a branch comes away alone), the server lets trees fall whole, the player has not turned it off for
 * themselves, they are not sneaking, and they hold an axe. It answers the rules, not the shape: a log
 * that turns out not to stand in a tree (a log wall, a tree too big to fell whole) is still answered true,
 * and then comes down one log at a time. Server side only, after Better Trees has initialised.
 *
 * <p>A mod calling this should find it through {@code FabricLoader.isModLoaded("better-trees-justfatlard")}
 * and catch {@link LinkageError}, for a Better Trees older than this class.
 */
public final class TreeFelling {
	private TreeFelling() {}

	public static boolean fells(ServerPlayer player, BlockState state) {
		return Felling.fells(player, state, player.getMainHandItem());
	}
}
