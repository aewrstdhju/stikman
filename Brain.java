package com.example.stickmen;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.stream.Collectors;

public final class Brain {
    private Brain() {}

    public static void hear(ServerPlayer player, String text) {
        List<StickmanEntity> near = player.level().getEntitiesOfClass(StickmanEntity.class,
                player.getBoundingBox().inflate(16), s -> s.isAlive() && !s.isDowned() && s.belongsTo(player));
        if (near.isEmpty()) return;

        // Если названо имя, отвечает только этот стикмен
        String phrase = " " + Intents.normalize(text) + " ";
        List<StickmanEntity> targets = near;
        String cleaned = text.toLowerCase().replace('ё', 'е');
        for (StickmanEntity s : near) {
            String name = Intents.normalize(s.stickName());
            if (phrase.contains(" " + name + " ")) {
                targets = List.of(s);
                cleaned = cleaned.replace(name, " ");
                break;
            }
        }

        List<Script.Command> commands = Intents.normalize(cleaned).isEmpty()
                ? List.of(new Script.Command("WAVE", 8)) : Script.fromSpeech(cleaned);

        String code = commands.stream().map(Script.Command::toString).collect(Collectors.joining("; "));
        String names = targets.stream().map(StickmanEntity::stickName).collect(Collectors.joining(", "));
        player.sendSystemMessage(Component.literal("§7[" + names + "] код: " + code));

        // Дом строит только один, остальные не получают BUILD
        for (int i = 0; i < targets.size(); i++) {
            boolean builder = i == 0;
            List<Script.Command> own = commands.stream()
                    .filter(c -> builder || !c.name().equals("BUILD")).toList();
            if (!own.isEmpty()) targets.get(i).run(own, player);
        }
    }
}
