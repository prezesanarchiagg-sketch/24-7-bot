package dev.pocketphone;

import dev.pocketphone.net.Payloads;
import dev.pocketphone.server.PhoneServer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PocketPhone implements ModInitializer {
    public static final String MOD_ID = "pocketphone";
    public static final Logger LOG = LoggerFactory.getLogger("PocketPhone");

    private static final RegistryKey<Item> PHONE_KEY = RegistryKey.of(RegistryKeys.ITEM, id("phone"));
    public static final Item PHONE = Registry.register(Registries.ITEM, PHONE_KEY,
            new PhoneItem(new Item.Settings().registryKey(PHONE_KEY).maxCount(1)));

    /** Set by the client entrypoint so the item can open the phone without touching client classes. */
    public static Runnable openPhoneHook = () -> {};

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(PHONE));
        Payloads.register();
        PhoneServer.init();
        LOG.info("Pocket Phone loaded");
    }
}
