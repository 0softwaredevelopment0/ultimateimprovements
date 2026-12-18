package net.luckperms.api.model.user;

import java.util.UUID;

/** Minimal stub of the LuckPerms UserManager loaded-user lookup. */
public interface UserManager {
    User getUser(UUID uniqueId);
}
