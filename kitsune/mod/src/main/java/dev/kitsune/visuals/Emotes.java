package dev.kitsune.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.math.MathHelper;

/**
 * Simple emotes that pose your own player model. They are client-side only: other players see them
 * only if they use something like Emotecraft.
 */
public final class Emotes {
    private Emotes() {}

    public enum Emote {
        WAVE("Wave", 60), DAB("Dab", 40), DANCE("Dance", 0), CLAP("Clap", 60),
        SALUTE("Salute", 50), ZOMBIE("Zombie", 0), FACEPALM("Facepalm", 50), CHEER("Cheer", 50);

        public final String label;
        /** Length in ticks; 0 = loops until you move. */
        public final int length;

        Emote(String label, int length) {
            this.label = label;
            this.length = length;
        }
    }

    private static Emote current;
    private static long startTick;
    private static long ticks;
    private static Perspective savedPerspective;

    public static Emote current() {
        return current;
    }

    public static void play(Emote e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !VisualsConfig.get().emotes.enabled) return;
        current = e;
        startTick = ticks;
        if (VisualsConfig.get().emotes.thirdPerson && savedPerspective == null) {
            savedPerspective = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        }
    }

    public static void stop() {
        current = null;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (savedPerspective != null) {
            mc.options.setPerspective(savedPerspective);
            savedPerspective = null;
        }
    }

    public static void tick(MinecraftClient mc) {
        ticks++;
        if (current == null) return;
        if (mc.player == null) {
            stop();
            return;
        }
        boolean moving = mc.player.input != null
                && (mc.player.input.movementForward != 0 || mc.player.input.movementSideways != 0 || mc.player.input.jumping);
        if (moving || (current.length > 0 && ticks - startTick > current.length)) stop();
    }

    /** Called from the player model after vanilla posed it. */
    public static void pose(PlayerEntityModel<?> m, float animationProgress) {
        if (current == null) return;
        float t = animationProgress;
        float s = MathHelper.sin(t * 0.6f);
        reset(m.rightArm);
        reset(m.leftArm);
        switch (current) {
            case WAVE -> {
                m.rightArm.pitch = -2.9f;
                m.rightArm.roll = -0.25f + 0.45f * MathHelper.sin(t * 0.7f);
            }
            case DAB -> {
                m.head.pitch = 0.7f;
                m.head.yaw = -0.7f;
                m.rightArm.pitch = -1.6f;
                m.rightArm.yaw = 0.9f;
                m.rightArm.roll = 0f;
                m.leftArm.pitch = -2.4f;
                m.leftArm.roll = 0.9f;
            }
            case DANCE -> {
                m.rightArm.roll = 0.35f + 0.6f * s;
                m.leftArm.roll = -0.35f + 0.6f * s;
                m.rightArm.pitch = -0.3f * MathHelper.cos(t * 0.6f);
                m.leftArm.pitch = 0.3f * MathHelper.cos(t * 0.6f);
                m.head.roll = 0.15f * s;
                m.body.yaw = 0.2f * s;
            }
            case CLAP -> {
                float open = 0.25f + 0.3f * Math.abs(MathHelper.sin(t * 0.8f));
                m.rightArm.pitch = -1.35f;
                m.leftArm.pitch = -1.35f;
                m.rightArm.yaw = -open;
                m.leftArm.yaw = open;
            }
            case SALUTE -> {
                m.rightArm.pitch = -2.3f;
                m.rightArm.yaw = -0.55f;
                m.rightArm.roll = 0.35f;
            }
            case ZOMBIE -> {
                m.rightArm.pitch = -1.55f + 0.06f * s;
                m.leftArm.pitch = -1.55f - 0.06f * s;
            }
            case FACEPALM -> {
                m.head.pitch = 0.45f;
                m.rightArm.pitch = -2.0f;
                m.rightArm.yaw = -0.45f;
            }
            case CHEER -> {
                float up = -2.8f + 0.25f * MathHelper.sin(t * 0.9f);
                m.rightArm.pitch = up;
                m.leftArm.pitch = up;
                m.rightArm.roll = 0.3f;
                m.leftArm.roll = -0.3f;
            }
        }
        // Keep the outer skin layer glued to the arms/body/head.
        m.rightSleeve.copyTransform(m.rightArm);
        m.leftSleeve.copyTransform(m.leftArm);
        m.jacket.copyTransform(m.body);
        m.hat.copyTransform(m.head);
    }

    private static void reset(ModelPart p) {
        p.pitch = 0;
        p.yaw = 0;
        p.roll = 0;
    }
}
