package dev.spearswap.compat;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

/** The few calls that differ between Minecraft versions (this copy: 1.21.11). */
public final class Compat {
    private Compat() {}
    public static final boolean HAS_SPEARS = true;
    private static KeyBinding.Category category;

    public static KeyBinding key(String name, int glfwKey) {
        if (category == null) category = KeyBinding.Category.create(Identifier.of("spearswap", "keys"));
        return new KeyBinding(name, InputUtil.Type.KEYSYM, glfwKey, category);
    }

    public static int selected(PlayerEntity p) { return p.getInventory().getSelectedSlot(); }
    public static void select(PlayerEntity p, int slot) { p.getInventory().setSelectedSlot(slot); }

    /** Dev test only: run a command on the singleplayer server. */
    public static void run(net.minecraft.server.MinecraftServer s, String cmd) { s.getCommandManager().parseAndExecute(s.getCommandSource(), cmd); }

    /** Whether the held weapon is charged enough to attack (1.21.1 has no minimum). */
    public static boolean readyToAttack(PlayerEntity p) { return !p.isBelowMinimumAttackCharge(p.getMainHandStack(), 0); }
}
