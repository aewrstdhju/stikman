package com.example.stickmen;

import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Офлайн-распознавание русской речи (Vosk) внутри мода.
 * Всё состояние меняется только в одном фоновом потоке.
 */
public final class SpeechRecognition {
    private static final String MODEL_NAME = "vosk-model-small-ru-0.22";
    private static final String MODEL_URL = "https://alphacephei.com/vosk/models/" + MODEL_NAME + ".zip";
    private static final long PAUSE_MS = 700; // тишина = фраза закончена

    private static final class Speaker {
        final Recognizer recognizer;
        final StringBuilder text = new StringBuilder();
        long lastSound;

        Speaker(Recognizer recognizer) {
            this.recognizer = recognizer;
        }
    }

    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "stickmen-speech");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<UUID, Speaker> SPEAKERS = new HashMap<>();
    private static Model model;
    private static boolean failed;

    static {
        WORKER.scheduleWithFixedDelay(SpeechRecognition::finishPhrases, 100, 100, TimeUnit.MILLISECONDS);
    }

    /** Кусок звука игрока: 48 кГц, моно. */
    public static void accept(UUID player, short[] pcm) {
        WORKER.execute(() -> {
            try {
                if (!load(player)) return;
                Speaker speaker = SPEAKERS.get(player);
                if (speaker == null) {
                    speaker = new Speaker(new Recognizer(model, 48000F));
                    SPEAKERS.put(player, speaker);
                }
                speaker.lastSound = System.currentTimeMillis();
                if (speaker.recognizer.acceptWaveForm(pcm, pcm.length)) {
                    append(speaker, speaker.recognizer.getResult());
                }
            } catch (Throwable e) {
                fail(player, e);
            }
        });
    }

    private static boolean load(UUID player) throws IOException {
        if (model != null) return true;
        if (failed) return false;
        // чтобы библиотека Vosk нашлась внутри jar мода
        Thread.currentThread().setContextClassLoader(SpeechRecognition.class.getClassLoader());
        Path folder = FMLPaths.CONFIGDIR.get().resolve("stickmen");
        Path target = folder.resolve(MODEL_NAME);
        if (!Files.isDirectory(target)) {
            tell(player, "Стикмены: скачиваю русскую речевую модель, подождите...");
            download(folder, target);
        }
        model = new Model(target.toString());
        tell(player, "Стикмены: голос готов, повторите команду");
        return false; // звук, накопившийся за время загрузки, уже неактуален
    }

    private static void download(Path folder, Path target) throws IOException {
        Path temp = folder.resolve("download");
        Files.createDirectories(temp);
        var connection = new URL(MODEL_URL).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        try (InputStream in = connection.getInputStream(); ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                Path file = temp.resolve(entry.getName()).normalize();
                if (!file.startsWith(temp)) throw new IOException("Плохой путь в архиве");
                if (entry.isDirectory()) {
                    Files.createDirectories(file);
                } else {
                    Files.createDirectories(file.getParent());
                    Files.copy(zip, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        Files.move(temp.resolve(MODEL_NAME), target); // только после полной загрузки
    }

    private static void append(Speaker speaker, String json) {
        String part = JsonParser.parseString(json).getAsJsonObject().get("text").getAsString();
        if (!part.isEmpty()) speaker.text.append(part).append(' ');
    }

    private static void finishPhrases() {
        try {
            var iterator = SPEAKERS.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                Speaker speaker = entry.getValue();
                if (System.currentTimeMillis() - speaker.lastSound < PAUSE_MS) continue;
                append(speaker, speaker.recognizer.getFinalResult());
                speaker.recognizer.close();
                iterator.remove();
                String text = speaker.text.toString().trim();
                if (!text.isEmpty()) deliver(entry.getKey(), text);
            }
        } catch (Throwable e) {
            System.err.println("[stickmen] Ошибка распознавания: " + e);
        }
    }

    private static void deliver(UUID id, String text) {
        onPlayer(id, player -> {
            player.sendOverlayMessage(Component.literal("🎤 " + text));
            Brain.hear(player, text);
        });
    }

    private static void tell(UUID id, String message) {
        onPlayer(id, player -> player.sendSystemMessage(Component.literal(message)));
    }

    private static void fail(UUID player, Throwable error) {
        failed = true;
        error.printStackTrace();
        tell(player, "Стикмены: голос не запустился: " + error);
    }

    private static void onPlayer(UUID id, java.util.function.Consumer<ServerPlayer> action) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) action.accept(player);
        });
    }
}
