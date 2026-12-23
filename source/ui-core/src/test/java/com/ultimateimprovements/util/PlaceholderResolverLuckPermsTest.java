package com.ultimateimprovements.util;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedDataManager;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.user.UserManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test for the LuckPerms reflection hook: the previous version
 * looked up the wrong UserManager package, a non-existent getIfLoaded method
 * and invoked getPrefix directly on CachedData, so the hook never enabled.
 */
class PlaceholderResolverLuckPermsTest {

    @AfterEach
    void tearDown() {
        LuckPermsProvider.reset();
    }

    @Test
    void hookInitialisesAndReadsPrefixSuffixAndGroup() {
        UUID uuid = UUID.randomUUID();
        CachedMetaData meta = new CachedMetaData() {
            @Override public String getPrefix() { return "Admin"; }
            @Override public String getSuffix() { return "suffix"; }
            @Override public String getPrimaryGroup() { return "admin"; }
        };
        CachedDataManager cachedData = () -> meta;
        User user = () -> cachedData;
        UserManager userManager = id -> id.equals(uuid) ? user : null;
        LuckPerms luckPerms = () -> userManager;
        LuckPermsProvider.install(luckPerms);

        PlaceholderResolver.initLuckPermsHook();

        assertTrue(PlaceholderResolver.isLuckPermsAvailable());
        assertEquals("Admin",
                PlaceholderResolver.getLuckPermsMeta(uuid, PlaceholderResolver.lpMetaDataGetPrefix));
        assertEquals("suffix",
                PlaceholderResolver.getLuckPermsMeta(uuid, PlaceholderResolver.lpMetaDataGetSuffix));
        assertEquals("admin",
                PlaceholderResolver.getLuckPermsMeta(uuid, PlaceholderResolver.lpMetaDataGetPrimaryGroup));
        assertEquals("",
                PlaceholderResolver.getLuckPermsMeta(UUID.randomUUID(), PlaceholderResolver.lpMetaDataGetPrefix));
    }
}
