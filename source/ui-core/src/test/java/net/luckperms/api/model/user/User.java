package net.luckperms.api.model.user;

import net.luckperms.api.cacheddata.CachedDataManager;

/** Minimal stub of the LuckPerms User cached data accessor. */
public interface User {
    CachedDataManager getCachedData();
}
