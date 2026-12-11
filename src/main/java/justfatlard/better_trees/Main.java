package justfatlard.better_trees;

import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main implements ModInitializer {

    public static final String MOD_ID = "better-trees-justfatlard";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Vanilla leaf block → its corresponding LeafStairsBlock. Populated during onInitialize. */
    public static final Map<Block, LeafStairsBlock> LEAF_STAIRS_MAP = new LinkedHashMap<>();
    /**
     * Cap block → its stairs, for the huge mushrooms and fungi. A cap is solid and never decays,
     * so a plain vanilla stair of it is the right block; only the edge rule is shared with leaves.
     */
    public static final Map<Block, net.minecraft.world.level.block.StairBlock> CAP_STAIRS_MAP = new LinkedHashMap<>();
    private static final Object[][] CAP_TYPES = {
        { Blocks.RED_MUSHROOM_BLOCK,   "red_mushroom_cap"   },
        { Blocks.BROWN_MUSHROOM_BLOCK, "brown_mushroom_cap" },
        { Blocks.NETHER_WART_BLOCK,    "nether_wart_cap"    },
        { Blocks.WARPED_WART_BLOCK,    "warped_wart_cap"    },
    };

    // Each entry: [vanilla leaves block, block ID suffix]
    private static final Object[][] LEAF_TYPES = {
        { Blocks.OAK_LEAVES,      "oak"      },
        { Blocks.SPRUCE_LEAVES,   "spruce"   },
        { Blocks.BIRCH_LEAVES,    "birch"    },
        { Blocks.JUNGLE_LEAVES,   "jungle"   },
        { Blocks.ACACIA_LEAVES,   "acacia"   },
        { Blocks.DARK_OAK_LEAVES, "dark_oak" },
        { Blocks.CHERRY_LEAVES,    "cherry"    },
        { Blocks.MANGROVE_LEAVES,  "mangrove"  },
        { Blocks.PALE_OAK_LEAVES,  "pale_oak"  },
        // Poplar arrived in 26.3 with three leaf colours off a single log and a single grower.
        { Blocks.RED_POPLAR_LEAVES,    "red_poplar"    },
        { Blocks.ORANGE_POPLAR_LEAVES, "orange_poplar" },
        { Blocks.YELLOW_POPLAR_LEAVES, "yellow_poplar" },
        // Azalea grows on oak logs but its leaves are its own, and they end in a box like any
        // other without stairs of their own. Untinted, like cherry.
        { Blocks.AZALEA_LEAVES,           "azalea"           },
        { Blocks.FLOWERING_AZALEA_LEAVES, "flowering_azalea" },
    };

    @Override
    public void onInitialize() {
        boolean pandorical = PandoricalApi.isAvailable();

        for (Object[] type : LEAF_TYPES) {
            Block vanillaLeaves = (Block) type[0];
            String name        = (String) type[1];
            String blockId     = name + "_leaf_stairs";

            ResourceKey<Block> key = ResourceKey.create(
                Registries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, blockId));

            LeafStairsBlock stairsBlock = new LeafStairsBlock(
                BlockBehaviour.Properties.ofFullCopy(vanillaLeaves)
                    .setId(key)
                    .overrideLootTable(vanillaLeaves.getLootTable()));

            LEAF_STAIRS_MAP.put(vanillaLeaves, stairsBlock);
            Registry.register(BuiltInRegistries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, blockId), stairsBlock);

            // No item is ever registered for these, so anything wanting to draw one
            // has to be told what to draw instead.
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("block-tip")) {
                justfatlard.better_trees.integration.LeafTipRegistration.register(
                    blockId, BuiltInRegistries.BLOCK.getKey(vanillaLeaves).toString());
            }

            if (pandorical) {
                PandoricalApi.content().registerBlock(
                    MOD_ID + ":" + blockId,
                    new BlockRegistration().baseBlock(
                        BuiltInRegistries.BLOCK.getKey(vanillaLeaves).toString()));
            }
        }

        for (Object[] type : CAP_TYPES) {
            Block cap = (Block) type[0];
            String blockId = type[1] + "_stairs";
            String capId = BuiltInRegistries.BLOCK.getKey(cap).toString();
            ResourceKey<Block> key = ResourceKey.create(
                Registries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, blockId));
            net.minecraft.world.level.block.StairBlock stairs = new net.minecraft.world.level.block.StairBlock(
                cap.defaultBlockState(),
                BlockBehaviour.Properties.ofFullCopy(cap).setId(key).overrideLootTable(cap.getLootTable()));
            CAP_STAIRS_MAP.put(cap, stairs);
            Registry.register(BuiltInRegistries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, blockId), stairs);
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("block-tip")) {
                justfatlard.better_trees.integration.LeafTipRegistration.register(blockId, capId);
            }
            if (pandorical) {
                PandoricalApi.content().registerBlock(MOD_ID + ":" + blockId, new BlockRegistration().baseBlock(capId));
            }
        }
        if (pandorical) {
            PandoricalApi.content().registerModAssets(MOD_ID);
            registerBlockTints();

            // Trees here are built to be looked at from outside, and the inside of a crown is a
            // few thousand faces nobody will ever stand in. Asking for the culling rather than
            // leaving it to each player's config is the point of having the option be
            // server-settable: somebody who installed this mod asked for the big canopies, not
            // for the bill that comes with drawing their interiors.
            PandoricalApi.render().cullLeaves(true);
        }

        justfatlard.better_trees.felling.Felling.register();

        LOGGER.info("Loaded better-trees");
    }

    /**
     * Matches vanilla's per-species leaf tint: oak/jungle/acacia/dark_oak/mangrove use
     * biome-dependent foliage color; spruce/birch use fixed constants; cherry/pale_oak
     * are untinted in vanilla, so their stairs need no registration either.
     */
    private static void registerBlockTints() {
        var tints = PandoricalApi.blockTints();

        tints.foliage(
            MOD_ID + ":oak_leaf_stairs",
            MOD_ID + ":jungle_leaf_stairs",
            MOD_ID + ":acacia_leaf_stairs",
            MOD_ID + ":dark_oak_leaf_stairs",
            MOD_ID + ":mangrove_leaf_stairs"
        );
        // ARGB, not RGB: the tint is fed to ARGB.multiply against the quad color, so
        // a zero alpha byte multiplies the quad's alpha to zero. These are exactly
        // vanilla's FoliageColor.FOLIAGE_EVERGREEN / FOLIAGE_BIRCH, alpha included.
        tints.constant(0xFF619961, MOD_ID + ":spruce_leaf_stairs");
        tints.constant(0xFF80A755, MOD_ID + ":birch_leaf_stairs");
    }
}
