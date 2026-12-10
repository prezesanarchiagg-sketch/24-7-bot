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

    private static final class Extra {
        final ItemRenderState belt = new ItemRenderState();
        boolean hasBelt, onArm, holding, gui;
        Arm phoneArm = Arm.LEFT;
        Arm side = Arm.LEFT;
        java.util.UUID id;
    }

    private static final Map<PlayerEntityRenderState, Extra> extras = new WeakHashMap<>();

    private static final ItemStack[][] phones = new ItemStack[dev.pocketphone.client.Cosmetics.PHONES.size()][dev.pocketphone.client.Cosmetics.STICKERS.size()];

    /** The phone item for a design and sticker (each has its own 3D model). */
    public static ItemStack phoneStack(int design, int sticker) {
        if (design < 0 || design >= phones.length) design = 0;
        if (sticker < 0 || sticker >= phones[0].length) sticker = 0;
        if (phones[design][sticker] == null) {
            ItemStack st = new ItemStack(Items.PAPER);
            st.set(DataComponentTypes.ITEM_MODEL, PocketPhone.id("phone_" + dev.pocketphone.client.Cosmetics.PHONES.get(design).id() + (sticker > 0 ? "_s" + sticker : "")));
            phones[design][sticker] = st;
        }
        return phones[design][sticker];
    }

    public static boolean holding(PlayerLikeEntity p) {
        return (p.getDataTracker().get(FakePlayer.PARTS) & BIT) != 0;
    }

    public static void init() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> r) {
                helper.register(new Belt(r));
                helper.register(new CosmeticLayer(r));
            }
        });
    }

    /** Marks a player drawn in a menu preview: the pet sits on the shoulder and no trail is drawn. */
    public static void markGui(Object s) {
        if (s instanceof PlayerEntityRenderState ps && extras.get(ps) != null) extras.get(ps).gui = true;
    }

    /** Called after the game filled in what a player is holding for this frame. */
    public static void update(PlayerLikeEntity p, PlayerEntityRenderState s) {
        Extra x = extras.get(s);
        if (x == null) extras.put(s, x = new Extra());
        x.hasBelt = x.holding = x.gui = false;
        x.id = p.getUuid();
        if (!holding(p) || p.isSpectator() || p.isSleeping()) return;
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
        dev.pocketphone.client.Cosmetics.Look lk = dev.pocketphone.client.Cosmetics.of(p.getUuid());
        ItemStack ph = phoneStack(lk.phone(), lk.sticker());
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
        if (x == null) return;
        if (dev.pocketphone.client.Emotes.apply(x.id, model.head, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg)) return;
        if (!x.holding) return;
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

    private static final net.minecraft.util.Identifier WHITE = PocketPhone.id("textures/misc/white.png");

    /** Hats, wings and auras: animated 3D boxes attached to the head, body or feet. */
    private static final class CosmeticLayer extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
        CosmeticLayer(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState s, float limbAngle, float limbDistance) {
            Extra x = extras.get(s);
            if (x == null || x.id == null || s.invisible) return;
            dev.pocketphone.client.Cosmetics.Look look = dev.pocketphone.client.Cosmetics.of(x.id);
            if (look.hat() == 0 && look.back() == 0 && look.aura() == 0 && look.pet() == 0 && look.cape() == 0 && look.trail() == 0) return;
            double t = dev.pocketphone.client.CosmeticRender.time(x.id);
            PlayerEntityModel model = getContextModel();
            if (look.hat() > 0) {
                m.push();
                model.head.applyTransform(m);
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.CosmeticRender.head(dev.pocketphone.client.Cosmetics.HATS.get(look.hat()).id(), t, a, b));
                m.pop();
            }
            if (look.back() > 0) {
                m.push();
                model.body.applyTransform(m);
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.CosmeticRender.back(dev.pocketphone.client.Cosmetics.BACKS.get(look.back()).id(), t, a, b));
                m.pop();
            }
            if (look.cape() > 0) {
                m.push();
                model.body.applyTransform(m);
                float swing = Math.min(1f, limbDistance);
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.CosmeticRender.cape(dev.pocketphone.client.Cosmetics.CAPES.get(look.cape()).id(), t, swing, a, b));
                m.pop();
            }
            dev.pocketphone.client.Settings cst = dev.pocketphone.client.Settings.get();
            if (look.pet() > 0) {
                String petId = dev.pocketphone.client.Cosmetics.PETS.get(look.pet()).id();
                float[] at = cst.petFollow && !x.gui ? dev.pocketphone.client.Companion.pet(x.id, petId, s.x, s.y, s.z, s.bodyYaw) : null;
                m.push();
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.CosmeticRender.pet(petId, t, a, b, at));
                m.pop();
            }
            if (look.trail() > 0 && cst.trailRibbon && !x.gui) {
                dev.pocketphone.client.Cosmetics.Item tr = dev.pocketphone.client.Cosmetics.TRAILS.get(look.trail());
                m.push();
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.Companion.ribbon(x.id, tr.id(), tr.color(), s.x, s.y, s.z, s.bodyYaw, b));
                m.pop();
            }
            if (look.aura() > 0) {
                m.push();
                draw(m, queue, light, (a, b) -> dev.pocketphone.client.CosmeticRender.aura(dev.pocketphone.client.Cosmetics.AURAS.get(look.aura()).id(), t, a, b));
                m.pop();
            }
        }

        private static void draw(MatrixStack m, OrderedRenderCommandQueue queue, int light,
                                 java.util.function.BiConsumer<dev.pocketphone.client.Mesh, dev.pocketphone.client.Mesh> build) {
            dev.pocketphone.client.Mesh solid = new dev.pocketphone.client.Mesh(), glow = new dev.pocketphone.client.Mesh();
            build.accept(solid, glow);
            m.push();
            m.scale(1 / 16f, 1 / 16f, 1 / 16f);
            if (!solid.isEmpty()) queue.submitCustom(m, net.minecraft.client.render.RenderLayers.entityTranslucent(WHITE),
                    (entry, vc) -> solid.emit(entry, vc, light, OverlayTexture.DEFAULT_UV));
            if (!glow.isEmpty()) queue.submitCustom(m, net.minecraft.client.render.RenderLayers.entityTranslucentEmissive(WHITE),
                    (entry, vc) -> glow.emit(entry, vc, 0xF000F0, OverlayTexture.DEFAULT_UV));
            m.pop();
        }
    }
}
