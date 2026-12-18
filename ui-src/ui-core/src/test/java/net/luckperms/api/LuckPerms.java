package net.luckperms.api;

import net.luckperms.api.model.user.UserManager;

/**
 * Minimal stub of the LuckPerms API surface used by PlaceholderResolver's
 * reflection hook. Mirrors the real packages and method signatures so a wrong
 * class or method name fails the hook test the same way it fails at runtime.
 */
public interface LuckPerms {
    UserManager getUserManager();
}
