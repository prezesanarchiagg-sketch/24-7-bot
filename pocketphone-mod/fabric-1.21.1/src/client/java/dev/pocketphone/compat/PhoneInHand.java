package dev.pocketphone.compat;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.ModelWithArms;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/**
 * Shows other Pocket Phone players holding their phone. While someone has the phone out, their game sets a
 * spare bit in the skin-layer settings every client already shares; we see that bit and put a phone in their
 * off hand. Whatever was in that hand moves to their belt (or onto their arm if they wear a chestplate but no leggings).
 */
public final class PhoneInHand {
    private PhoneInHand() {}

    public static final int BIT = 0x80;
    private static final Identifier MODEL = PocketPhone.id("item/phone");
    /** A stand-in stack; seeing this exact object in a hand means "draw the phone model". */
    public static final ItemStack PHONE = new ItemStack(Items.PAPER);

    public static boolean holding(LivingEntity e) {
        return e instanceof PlayerEntity p && (p.getDataTracker().get(FakePlayer.PARTS) & BIT) != 0 && !p.isSpectator() && !p.isSleeping();
    }

    public static void init() {
        ModelLoadingPlugin.register(ctx -> ctx.addModels(MODEL));
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer r) helper.register(new Belt(r));
        });
    }

    /** What the held-item renderer should draw in the off hand. */
    public static ItemStack offHand(LivingEntity e) {
        return holding(e) ? PHONE : e.getOffHandStack();
    }

    /** Draws the phone in a hand, with the same hand transforms the game uses for held items. */
    public static void renderPhone(ModelWithArms model, Arm arm, MatrixStack m, VertexConsumerProvider v, int light) {
        BakedModel baked = MinecraftClient.getInstance().getBakedModelManager().getModel(MODEL);
        if (baked == null) return;
        boolean left = arm == Arm.LEFT;
        m.push();
        model.setArmAngle(arm, m);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
        m.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
        MinecraftClient.getInstance().getItemRenderer().renderItem(PHONE,
                left ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND,
                left, m, v, light, OverlayTexture.DEFAULT_UV, baked);
        m.pop();
    }

    /** Raises the arm holding the phone in front of them, like they're looking at the screen. */
    public static void adjustArms(PlayerEntityModel<?> model, LivingEntity e) {
        if (!holding(e)) return;
        boolean left = e.getMainArm().getOpposite() == Arm.LEFT;
        var arm = left ? model.leftArm : model.rightArm;
        float swing = arm.pitch * 0.15f;
        arm.pitch = -1.05f + swing + Math.max(-0.4f, Math.min(0.4f, model.head.pitch * 0.5f));
        arm.yaw = (left ? 0.32f : -0.32f) + model.head.yaw * 0.3f;
        arm.roll = 0;
        (left ? model.leftSleeve : model.rightSleeve).copyTransform(arm);
    }

    /** Draws the moved item at the hip, or strapped to the upper arm. */
    private static final class Belt extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
        Belt(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, VertexConsumerProvider v, int light, AbstractClientPlayerEntity p, float limbAngle,
                           float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
            if (!holding(p) || p.isInvisible()) return;
            ItemStack item = p.getOffHandStack();
            if (item.isEmpty()) return;
            Arm off = p.getMainArm().getOpposite();
            boolean onArm = !p.getEquippedStack(EquipmentSlot.CHEST).isEmpty() && p.getEquippedStack(EquipmentSlot.LEGS).isEmpty();
            PlayerEntityModel<AbstractClientPlayerEntity> model = getContextModel();
            float side = off == Arm.LEFT ? 1 : -1;
            m.push();
            if (onArm) {
                (off == Arm.LEFT ? model.leftArm : model.rightArm).rotate(m);
                m.translate(side * 0.22f, 0.22f, 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 90));
                m.scale(0.36f, 0.36f, 0.36f);
            } else {
                model.body.rotate(m);
                m.translate(side * 0.16f, 0.66f, -0.15f);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180 - side * 15));
                m.scale(0.36f, 0.36f, 0.36f);
            }
            MinecraftClient.getInstance().getItemRenderer().renderItem(p, item, ModelTransformationMode.FIXED, false, m, v, p.getWorld(),
                    light, OverlayTexture.DEFAULT_UV, p.getId());
            m.pop();
        }
    }
}
