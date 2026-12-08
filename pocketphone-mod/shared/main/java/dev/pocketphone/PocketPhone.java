package dev.pocketphone;

import dev.pocketphone.net.ClipPayloads;
import dev.pocketphone.net.MapPayloads;
import dev.pocketphone.server.ClipServer;
import dev.pocketphone.server.MapServer;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entrypoint. Texts, friends, calls and locations are client-only (they travel as /msg whispers).
 * The server part (optional) shares Tikitakis clips and merges everyone's explored map.
 */
public class PocketPhone implements ModInitializer {
    public static final String MOD_ID = "pocketphone";
    public static final Logger LOG = LoggerFactory.getLogger("PocketPhone");

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ClipPayloads.register();
        ClipServer.init();
        MapPayloads.register();
        MapServer.init();
        dev.pocketphone.net.CosmeticPayloads.register();
        dev.pocketphone.server.CosmeticServer.init();
    }
}
