package com.example.stickmen;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Маленький ИИ: сравнивает фразу с обучающими примерами по тройкам букв. */
public final class Intents {
    private record Example(String intent, Set<String> grams) {}
    private static final List<Example> EXAMPLES = load();

    private static List<Example> load() {
        List<Example> list = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(Intents.class.getResourceAsStream("/phrases.txt")), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] parts = line.split(":", 2);
                if (parts.length < 2) continue;
                for (String phrase : parts[1].split(",")) {
                    list.add(new Example(parts[0].trim(), grams(phrase)));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return list;
    }

    public static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^а-яa-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private static Set<String> grams(String text) {
        String s = " " + normalize(text) + " ";
        Set<String> set = new HashSet<>();
        for (int i = 0; i + 3 <= s.length(); i++) set.add(s.substring(i, i + 3));
        return set;
    }

    public static String classify(String text) {
        Set<String> input = grams(text);
        String best = "UNKNOWN";
        double bestScore = 0.38;
        for (Example ex : EXAMPLES) {
            long common = ex.grams.stream().filter(input::contains).count();
            double score = 2.0 * common / (input.size() + ex.grams.size());
            if (score > bestScore) {
                bestScore = score;
                best = ex.intent;
            }
        }
        return best;
    }
}
