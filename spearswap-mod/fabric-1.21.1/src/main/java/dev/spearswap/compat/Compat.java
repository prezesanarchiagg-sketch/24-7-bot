package dev.spearswap.compat;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;

/** The few calls that differ between Minecraft versions (this copy: 1.21.1). */
public final class Compat {
    private Compat() {}
    public static final boolean HAS_SPEARS = false;

    public static KeyBinding key(String name, int glfwKey) {
        return new KeyBinding(name, InputUtil.Type.KEYSYM, glfwKey, "key.category.spearswap");
    }

    public static int selected(PlayerEntity p) { return p.getInventory().selectedSlot; }
    public static void select(PlayerEntity p, int slot) { p.getInventory().selectedSlot = slot; }

    /** Dev test only: run a command on the singleplayer server. */
    public static void run(net.minecraft.server.MinecraftServer s, String cmd) { s.getCommandManager().executeWithPrefix(s.getCommandSource(), cmd); }

    /** Whether the held weapon is charged enough to attack (1.21.1 has no minimum). */
    public static boolean readyToAttack(PlayerEntity p) { return true; }
}
