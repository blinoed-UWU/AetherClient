package dev.aetherclient.client.friend;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

public final class FriendsManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static FriendsManager instance;

    private final Path file;
    private final Set<String> friends = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    public FriendsManager(File rootDir) {
        this.file = new File(rootDir, "friends.json").toPath();
        instance = this;
        load();
    }

    public static FriendsManager get() {
        return instance;
    }

    /**
     * Releases the static singleton and in-memory set on client unload without erasing friends.json on disk.
     */
    public static synchronized void resetInstance() {
        if (instance != null) {
            synchronized (instance) {
                instance.friends.clear();
            }
            instance = null;
        }
    }

    public synchronized boolean isFriend(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        return friends.contains(name.trim());
    }

    public synchronized boolean addFriend(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        boolean added = friends.add(name.trim());
        if (added) save();
        return added;
    }

    public synchronized boolean removeFriend(String name) {
        if (name == null) return false;
        boolean removed = friends.remove(name.trim());
        if (removed) save();
        return removed;
    }

    public synchronized void clear() {
        friends.clear();
        save();
    }

    public synchronized Set<String> getFriends() {
        return Collections.unmodifiableSet(new TreeSet<>(friends));
    }

    public synchronized void load() {
        if (!Files.exists(file)) return;
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            Set<String> loaded = GSON.fromJson(raw, new TypeToken<Set<String>>() {}.getType());
            if (loaded != null) {
                friends.clear();
                for (String s : loaded) {
                    if (s != null && !s.trim().isEmpty()) {
                        friends.add(s.trim());
                    }
                }
            }
        } catch (Throwable t) {
            System.err.println("[AetherClient] Failed to load friends: " + t.getMessage());
        }
    }

    public synchronized void save() {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(tmp, GSON.toJson(friends), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable t) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            System.err.println("[AetherClient] Failed to save friends: " + t.getMessage());
        }
    }
}
