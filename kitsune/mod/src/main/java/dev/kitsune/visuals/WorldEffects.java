package dev.kitsune.visuals;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** China hat and jump circles, drawn in the world after entities. */
public final class WorldEffects {
    private WorldEffects() {}

    private static final int SEGMENTS = 48;

    private record Circle(double x, double y, double z, long born) {}

    private static final List<Circle> circles = new ArrayList<>();
    private static final Map<Integer, Boolean> wasOnGround = new HashMap<>();
    private static ClientWorld lastWorld;
    private static long ticks;

    /** Called every client tick: detects jumps. */
    public static void tick(MinecraftClient mc) {
        ticks++;
        if (mc.world != lastWorld) {
            circles.clear();
            wasOnGround.clear();
            lastWorld = mc.world;
        }
        if (mc.world == null || mc.player == null) return;
        VisualsConfig.JumpCircles cfg = VisualsConfig.get().jumpCircles;
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            boolean ground = p.isOnGround();
            Boolean before = wasOnGround.put(p.getId(), ground);
            boolean isSelf = p == mc.player;
            if (!VisualsConfig.get().enabled || !cfg.enabled || (!isSelf && !cfg.showOthers)) continue;
            // Left the ground while moving up = a jump (works for other players too, using position deltas).
            if (Boolean.TRUE.equals(before) && !ground && p.getY() - p.prevY > 0.05 && !p.isSpectator()) {
                circles.add(new Circle(p.prevX, p.prevY, p.prevZ, ticks));
            }
        }
        circles.removeIf(c -> ticks - c.born > Math.max(4, cfg.durationTicks));
        if (circles.size() > 64) circles.subList(0, circles.size() - 64).clear();
    }

    public static void render(WorldRenderContext ctx) {
        VisualsConfig cfg = VisualsConfig.get();
        if (!cfg.enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || ctx.matrixStack() == null) return;
        float delta = ctx.tickCounter().getTickDelta(true);
        Camera camera = ctx.camera();
        Vec3d cam = camera.getPos();
        MatrixStack ms = ctx.matrixStack();

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);

        if (cfg.chinaHat.enabled) {
            for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
                boolean self = p == mc.player;
                if (!self && !cfg.chinaHat.showOthers) continue;
                if (p.isInvisible() || p.isSpectator()) continue;
                if (self && mc.options.getPerspective().isFirstPerson()) continue;
                drawHat(ms, cam, p, delta, cfg.chinaHat);
            }
        }
        if (cfg.jumpCircles.enabled && !circles.isEmpty()) {
            for (Circle c : circles) drawCircle(ms, cam, c, delta, cfg.jumpCircles);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void drawHat(MatrixStack ms, Vec3d cam, PlayerEntity p, float delta, VisualsConfig.ChinaHat cfg) {
        Vec3d pos = p.getLerpedPos(delta);
        double top = pos.y + p.getHeight() + (p.isInSneakingPose() ? 0.02 : 0.05);
        ms.push();
        ms.translate(pos.x - cam.x, top - cam.y, pos.z - cam.z);
        // Follow the head's yaw so the colour gradient turns with the player.
        float yaw = (float) Math.toRadians(-p.getYaw(delta));
        Matrix4f m = ms.peek().getPositionMatrix();
        float r = cfg.radius, h = cfg.height, a = Math.max(0.05f, Math.min(1f, cfg.opacity));

        BufferBuilder fan = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
        float[] apex = Colors.resolve(cfg.color, 0f);
        fan.vertex(m, 0, h, 0).color(lighten(apex[0]), lighten(apex[1]), lighten(apex[2]), Math.min(1f, a + 0.2f));
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = yaw + Math.PI * 2 * i / SEGMENTS;
            float[] c = Colors.resolve(cfg.color, (float) i / SEGMENTS);
            fan.vertex(m, (float) (Math.cos(ang) * r), 0, (float) (Math.sin(ang) * r)).color(c[0], c[1], c[2], a);
        }
        draw(fan);

        // Bright rim.
        RenderSystem.lineWidth(2f);
        BufferBuilder rim = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINE_STRIP, VertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = yaw + Math.PI * 2 * i / SEGMENTS;
            float[] c = Colors.resolve(cfg.color, (float) i / SEGMENTS);
            rim.vertex(m, (float) (Math.cos(ang) * r), 0, (float) (Math.sin(ang) * r)).color(c[0], c[1], c[2], 1f);
        }
        draw(rim);
        ms.pop();
    }

    private static void drawCircle(MatrixStack ms, Vec3d cam, Circle c, float delta, VisualsConfig.JumpCircles cfg) {
        float life = Math.max(4, cfg.durationTicks);
        float p = Math.min(1f, (ticks - c.born + delta) / life);
        float ease = 1f - (1f - p) * (1f - p) * (1f - p);
        float outer = cfg.radius * (0.25f + 0.75f * ease);
        float inner = outer * (0.72f + 0.16f * p);
        float alpha = Math.min(1f, (1f - p) * 1.1f);
        ms.push();
        ms.translate(c.x - cam.x, c.y - cam.y + 0.02, c.z - cam.z);
        Matrix4f m = ms.peek().getPositionMatrix();
        BufferBuilder strip = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        for (int i = 0; i <= SEGMENTS; i++) {
            double ang = Math.PI * 2 * i / SEGMENTS;
            float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
            float[] col = Colors.resolve(cfg.color, (float) i / SEGMENTS);
            // Bright outer edge fading to a soft glow inside.
            strip.vertex(m, cos * outer, 0, sin * outer).color(col[0], col[1], col[2], alpha);
            strip.vertex(m, cos * inner, 0, sin * inner).color(col[0], col[1], col[2], alpha * 0.35f);
        }
        draw(strip);
        ms.pop();
    }

    private static float lighten(float v) {
        return v + (1f - v) * 0.5f;
    }

    private static void draw(BufferBuilder b) {
        BuiltBuffer built = b.endNullable();
        if (built != null) BufferRenderer.drawWithGlobalProgram(built);
    }

}
