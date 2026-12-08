package com.example.stickmen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Переводит русскую просьбу в код заданий (без внешних нейросетей). */
public final class Script {
    public record Command(String name, int amount) {
        @Override
        public String toString() {
            return DIGGING.contains(name) ? name + " " + amount : name;
        }
    }

    private static final List<String> DIGGING = List.of(
            "WOOD", "STONE", "COAL", "IRON", "COPPER", "GOLD", "DIAMOND", "REDSTONE", "LAPIS", "EMERALD");
    private static final Map<String, Integer> NUMBERS = Map.ofEntries(
            Map.entry("один", 1), Map.entry("два", 2), Map.entry("три", 3), Map.entry("четыре", 4),
            Map.entry("пять", 5), Map.entry("шесть", 6), Map.entry("семь", 7), Map.entry("восемь", 8),
            Map.entry("девять", 9), Map.entry("десять", 10), Map.entry("пятнадцать", 15),
            Map.entry("двадцать", 20), Map.entry("двадцать пять", 25), Map.entry("тридцать", 30),
            Map.entry("сорок", 40), Map.entry("пятьдесят", 50), Map.entry("шестьдесят", 60));

    /** "добудь 10 дерева, отдай мне и станцуй" -> WOOD 10; GIVE; DANCE */
    public static List<Command> fromSpeech(String text) {
        List<Command> commands = new ArrayList<>();
        for (String piece : text.split("[,.;!?]")) {
            for (String part : Intents.normalize(piece).split("(^| )(и|потом|затем)( |$)")) {
                if (part.isBlank()) continue;
                int amount = 0;
                StringBuilder words = new StringBuilder();
                for (String word : part.trim().split(" ")) {
                    if (word.matches("\\d{1,3}")) amount += Integer.parseInt(word);
                    else if (NUMBERS.containsKey(word)) amount += NUMBERS.get(word);
                    else words.append(word).append(' ');
                }
                String intent = Intents.classify(words.toString());
                if (!intent.equals("UNKNOWN") && commands.size() < 8) {
                    commands.add(new Command(intent, amount == 0 ? 8 : Math.min(64, amount)));
                }
            }
        }
        if (commands.isEmpty()) commands.add(new Command("SHRUG", 8));
        return commands;
    }
}
