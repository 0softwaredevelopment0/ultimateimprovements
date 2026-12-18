package net.luckperms.api;

/** Minimal stub of LuckPermsProvider for the reflection hook test. */
public final class LuckPermsProvider {

    private static LuckPerms instance;

    private LuckPermsProvider() {}

    public static void install(LuckPerms luckPerms) {
        instance = luckPerms;
    }

    public static void reset() {
        instance = null;
    }

    public static LuckPerms get() {
        if (instance == null) {
            throw new IllegalStateException("LuckPerms is not loaded");
        }
        return instance;
    }
}
