package com.nyankoro.origamimod;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
//import com.nyankoro.origamimod.origami.OrieditaSmokeTest;

import com.nyankoro.origamimod.origami.OrigamiItemData;
import com.nyankoro.origamimod.origami.EquipmentLayout;

import net.minecraft.core.component.DataComponentType;

import java.util.function.Supplier;

import com.nyankoro.origamimod.network.OrigamiNetwork;

import com.nyankoro.origamimod.item.OrigamiItem;

import com.nyankoro.origamimod.entity.OrigamiDisplayEntity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(OrigamiMod.MODID)
public class OrigamiMod {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "origamimod";
    // Directly reference a slf4j logger
    public static final Logger LOGGER = LogUtils.getLogger();
    // Create a Deferred Register to hold Blocks which will all be registered under the "origamimod" namespace
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    // Create a Deferred Register to hold Items which will all be registered under the "origamimod" namespace
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public static final DeferredBlock<ProjectorBlock> PROJECTOR = BLOCKS.registerBlock(
            "origami_projector", ProjectorBlock::new, p -> p.mapColor(MapColor.SNOW).strength(2.5F)
                    .sound(net.minecraft.world.level.block.SoundType.METAL).lightLevel(s -> 5).noOcclusion());
    public static final DeferredItem<BlockItem> PROJECTOR_ITEM = ITEMS.registerSimpleBlockItem("origami_projector", PROJECTOR);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final java.util.function.Supplier<BlockEntityType<ProjectorEntity>> PROJECTOR_ENTITY =
            BLOCK_ENTITIES.register("origami_projector", () -> new BlockEntityType<>(
                    ProjectorEntity::new, PROJECTOR.get()));

    public static final DeferredBlock<OrigamiWorkbenchBlock> ORIGAMI_WORKBENCH = BLOCKS.registerBlock(
            "origami_workbench", OrigamiWorkbenchBlock::new,
            p -> p.mapColor(MapColor.SNOW).strength(2.5F).sound(net.minecraft.world.level.block.SoundType.METAL));
    public static final DeferredItem<BlockItem> ORIGAMI_WORKBENCH_ITEM =
            ITEMS.registerSimpleBlockItem("origami_workbench", ORIGAMI_WORKBENCH);
    /*
     * Origami ModのEntityType。
     */
    public static final DeferredRegister.Entities ENTITY_TYPES =
            DeferredRegister.createEntities(
                    MODID
            );


    /*
     * 壁へ配置する折り紙Entity。
     *
     * 現段階のbounding boxは
     * 1.5 x 1.5 block。
     *
     * 後で画像サイズ・scaleに応じた
     * 選択範囲へ調整する。
     */
    public static final DeferredHolder<
            EntityType<?>,
            EntityType<OrigamiDisplayEntity>
            >
            ORIGAMI_DISPLAY_ENTITY =
            ENTITY_TYPES.registerEntityType(
                    "origami_display",
                    OrigamiDisplayEntity::new,
                    MobCategory.MISC,
                    builder ->
                            builder
                                    .sized(
                                            1.5F,
                                            1.5F
                                    )
                                    .updateInterval(
                                            20
                                    )
            );
    // Create a Deferred Register to hold CreativeModeTabs which will all be registered under the "origamimod" namespace
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // Creates a new Block with the id "origamimod:example_block", combining the namespace and path
    public static final DeferredBlock<Block> EXAMPLE_BLOCK = BLOCKS.registerSimpleBlock("example_block", p -> p.mapColor(MapColor.STONE));
    // Creates a new BlockItem with the id "origamimod:example_block", combining the namespace and path
    public static final DeferredItem<BlockItem> EXAMPLE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("example_block", EXAMPLE_BLOCK);

    // Creates a new food item with the id "origamimod:example_id", nutrition 1 and saturation 2
    public static final DeferredItem<Item> EXAMPLE_ITEM = ITEMS.registerSimpleItem("example_item", p -> p.food(new FoodProperties.Builder()
            .alwaysEdible().nutrition(1).saturationModifier(2f).build()));

    /*
     * 折り紙ItemStack用Data Component。
     */
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(
                    Registries.DATA_COMPONENT_TYPE,
                    MODID
            );


    public static final Supplier<DataComponentType<java.util.UUID>> PHOTO_WORK =
            DATA_COMPONENTS.registerComponentType("photo_work", builder -> builder
                    .persistent(net.minecraft.core.UUIDUtil.CODEC)
                    .networkSynchronized(net.minecraft.core.UUIDUtil.STREAM_CODEC));

    // 保存済み頭装備との互換性のため、登録名 head_fit は維持する。
    public static final Supplier<DataComponentType<EquipmentLayout>> EQUIPMENT_FIT =
            DATA_COMPONENTS.registerComponentType("head_fit",
                    builder -> builder.persistent(EquipmentLayout.CODEC).networkSynchronized(EquipmentLayout.STREAM_CODEC));

    public static final Supplier<
            DataComponentType<OrigamiItemData>
            > ORIGAMI_DATA =
            DATA_COMPONENTS.registerComponentType(
                    "origami_data",
                    builder ->
                            builder
                                    .persistent(
                                            OrigamiItemData.CODEC
                                    )
                                    .networkSynchronized(
                                            OrigamiItemData.STREAM_CODEC
                                    )
            );



    /*
     * ユーザーが作成した折り紙を保持する汎用アイテム。
     *
     * 作品ごとに別のItemを登録するのではなく、
     * 将来的にはItemStack側に
     * origamiIdや色・用途などのデータを保持する。
     */
    public static final DeferredItem<OrigamiItem> ORIGAMI_ITEM =
            ITEMS.registerItem(
                    "origami_item",
                    OrigamiItem::new,
                    properties ->
                            properties.component(
                                    ORIGAMI_DATA.get(),
                                    OrigamiItemData.DEFAULT
                            )
            );

    // Creates a creative tab with the id "origamimod:example_tab" for the example item, that is placed after the combat tab
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> EXAMPLE_TAB = CREATIVE_MODE_TABS.register("example_tab", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.origamimod")) //The language key for the title of your CreativeModeTab
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> ORIGAMI_WORKBENCH_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(ORIGAMI_WORKBENCH_ITEM.get());
                output.accept(PROJECTOR_ITEM.get());
                output.accept(
                        EXAMPLE_ITEM.get()
                );

                output.accept(
                        ORIGAMI_ITEM.get()
                );// Add the example item to the tab. For your own tabs, this method is preferred over the event
            }).build());

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public OrigamiMod(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);

        modEventBus.addListener(
                OrigamiNetwork::registerPayloads
        );

        BLOCKS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);

        ENTITY_TYPES.register(
                modEventBus
        );

        DATA_COMPONENTS.register(
                modEventBus
        );

        ITEMS.register(modEventBus);

        CREATIVE_MODE_TABS.register(
                modEventBus
        );

        NeoForge.EVENT_BUS.register(this);

        modEventBus.addListener(this::addCreative);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC, "origamimod-server.toml");

        // OrieditaがMinecraft側から読み込めるか確認
        //OrieditaSmokeTest.run();
    }
    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(com.nyankoro.origamimod.origami.WornOrigami::setup);
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (Config.LOG_DIRT_BLOCK.getAsBoolean()) {
            LOGGER.info("DIRT BLOCK >> {}", BuiltInRegistries.BLOCK.getKey(Blocks.DIRT));
        }

        LOGGER.info("{}{}", Config.MAGIC_NUMBER_INTRODUCTION.get(), Config.MAGIC_NUMBER.getAsInt());

        Config.ITEM_STRINGS.get().forEach((item) -> LOGGER.info("ITEM >> {}", item));
    }

    // Add the example block item to the building blocks tab
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ORIGAMI_WORKBENCH_ITEM);
            event.accept(PROJECTOR_ITEM);
        }
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(EXAMPLE_BLOCK_ITEM);
        }
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }
}
