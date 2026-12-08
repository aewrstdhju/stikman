package com.example.stickmen;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

@Mod(StickmenMod.ID)
public class StickmenMod {
    public static final String ID = "stickmen";

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, ID);

    public static final DeferredHolder<EntityType<?>, EntityType<StickmanEntity>> STICKMAN =
            ENTITIES.register("stickman", id -> EntityType.Builder
                    .<StickmanEntity>of(StickmanEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final DeferredHolder<EntityType<?>, EntityType<PortalEntity>> PORTAL =
            ENTITIES.register("portal", id -> EntityType.Builder
                    .<PortalEntity>of(PortalEntity::new, MobCategory.MISC)
                    .sized(1.4F, 2.4F).clientTrackingRange(10).noSave()
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    public static final DeferredHolder<Item, Item> REVIVER = ITEMS.register("reviver",
            id -> new Item(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(16)));

    public StickmenMod(IEventBus modBus) {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::attributes);
        modBus.addListener(this::creativeTab);

        NeoForge.EVENT_BUS.addListener(this::onLogin);
        NeoForge.EVENT_BUS.addListener(this::onChat);
        NeoForge.EVENT_BUS.addListener(this::onCommands);
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(STICKMAN.get(), StickmanEntity.createAttributes().build());
    }

    private void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(REVIVER.get());
    }

    private void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag root = player.getPersistentData();
        CompoundTag saved = root.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if (saved.getBooleanOr("stickmenArrived", false)) return;
        saved.putBoolean("stickmenArrived", true);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        PortalEntity.open(player);
    }

    private void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        String text = event.getRawText();
        player.level().getServer().execute(() -> Brain.hear(player, text));
    }

    /** /stickmen - позвать к себе или открыть портал; follow / stay - приказы. */
    private void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stickmen")
                .executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    var own = own(player);
                    if (own.isEmpty()) {
                        PortalEntity.open(player);
                    } else {
                        own.stream().filter(s -> !s.isDowned())
                                .forEach(s -> s.teleportTo(player.getX(), player.getY(), player.getZ()));
                    }
                    return 1;
                })
                .then(Commands.literal("follow")
                        .executes(ctx -> order(ctx.getSource().getPlayerOrException(), "FOLLOW")))
                .then(Commands.literal("stay")
                        .executes(ctx -> order(ctx.getSource().getPlayerOrException(), "STAY"))));
    }

    private static List<StickmanEntity> own(ServerPlayer player) {
        return player.level().getEntitiesOfClass(StickmanEntity.class,
                player.getBoundingBox().inflate(128), s -> s.belongsTo(player));
    }

    private static int order(ServerPlayer player, String name) {
        var alive = own(player).stream().filter(s -> !s.isDowned()).toList();
        alive.forEach(s -> s.run(List.of(new Script.Command(name, 8)), player));
        player.sendSystemMessage(Component.literal(alive.isEmpty()
                ? "Рядом нет ваших стикменов"
                : name.equals("FOLLOW") ? "Стикмены идут за вами" : "Стикмены ждут на месте"));
        return alive.size();
    }
}
