package dev.pocketphone.compat;

import dev.pocketphone.PocketPhone;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Shows other Pocket Phone players holding their phone. While someone has the phone out, their game sets a
 * spare bit in the skin-layer settings every client already shares; we see that bit and put a phone in their
 * off hand. Whatever was in that hand moves to their belt (or onto their arm if they wear a chestplate but no leggings).
 */
public final class PhoneInHand {
    private PhoneInHand() {}

    public static final int BIT = 0x80;
    private static ItemStack phone;

    private static final class Extra {
        final ItemRenderState belt = new ItemRenderState();
        boolean hasBelt, onArm, holding;
        Arm phoneArm = Arm.LEFT;
        Arm side = Arm.LEFT;
    }

    private static final Map<PlayerEntityRenderState, Extra> extras = new WeakHashMap<>();

    public static ItemStack phoneStack() {
        if (phone == null) {
            phone = new ItemStack(Items.PAPER);
            phone.set(DataComponentTypes.ITEM_MODEL, PocketPhone.id("phone"));
        }
        return phone;
    }

    public static boolean holding(PlayerLikeEntity p) {
        return (p.getDataTracker().get(FakePlayer.PARTS) & BIT) != 0;
    }

    public static void init() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> r) helper.register(new Belt(r));
        });
    }

    /** Called after the game filled in what a player is holding for this frame. */
    public static void update(PlayerLikeEntity p, PlayerEntityRenderState s) {
        Extra x = extras.get(s);
        if (x != null) x.hasBelt = x.holding = false;
        if (!holding(p) || p.isSpectator() || p.isSleeping()) return;
        if (x == null) extras.put(s, x = new Extra());
        x.holding = true;
        ItemModelManager models = MinecraftClient.getInstance().getItemModelManager();
        Arm off = s.mainArm.getOpposite();
        x.phoneArm = off;
        ItemStack offItem = p.getOffHandStack();
        if (!offItem.isEmpty()) {
            models.updateForLivingEntity(x.belt, offItem, ItemDisplayContext.FIXED, p);
            x.hasBelt = true;
            x.side = off;
            boolean chest = !p.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
            boolean legs = !p.getEquippedStack(EquipmentSlot.LEGS).isEmpty();
            x.onArm = chest && !legs;
        }
        ItemStack ph = phoneStack();
        if (off == Arm.LEFT) {
            models.updateForLivingEntity(s.leftHandItemState, ph, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, p);
            s.leftHandItem = ph;
            s.leftArmPose = BipedEntityModel.ArmPose.ITEM;
        } else {
            models.updateForLivingEntity(s.rightHandItemState, ph, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, p);
            s.rightHandItem = ph;
            s.rightArmPose = BipedEntityModel.ArmPose.ITEM;
        }
    }

    /** Raises the arm holding the phone in front of them, like they're looking at the screen. */
    public static void adjustArms(PlayerEntityModel model, PlayerEntityRenderState s) {
        Extra x = extras.get(s);
        if (x == null || !x.holding) return;
        boolean left = x.phoneArm == Arm.LEFT;
        var arm = left ? model.leftArm : model.rightArm;
        float swing = arm.pitch * 0.15f; // keep a little of the walking swing
        arm.pitch = -1.05f + swing + Math.max(-0.4f, Math.min(0.4f, model.head.pitch * 0.5f));
        arm.yaw = (left ? 0.32f : -0.32f) + model.head.yaw * 0.3f;
        arm.roll = 0;
    }

    /** Draws the moved item at the hip, or strapped to the upper arm. */
    private static final class Belt extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
        Belt(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState s, float limbAngle, float limbDistance) {
            Extra x = extras.get(s);
            if (x == null || !x.hasBelt || s.invisible) return;
            PlayerEntityModel model = getContextModel();
            float side = x.side == Arm.LEFT ? 1 : -1;
            m.push();
            if (x.onArm) {
                // strapped to the outside of the upper arm
                (x.side == Arm.LEFT ? model.leftArm : model.rightArm).applyTransform(m);
                m.translate(side * 0.22f, 0.22f, 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 90));
                m.scale(0.36f, 0.36f, 0.36f);
            } else {
                // tucked in the belt at the front of the hip
                model.body.applyTransform(m);
                m.translate(side * 0.16f, 0.66f, -0.15f);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180 - side * 15));
                m.scale(0.36f, 0.36f, 0.36f);
            }
            x.belt.render(m, queue, light, OverlayTexture.DEFAULT_UV, s.outlineColor);
            m.pop();
        }
    }
}
