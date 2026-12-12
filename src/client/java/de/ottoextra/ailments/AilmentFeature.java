package de.ottoextra.ailments;

import de.ottoextra.OttoExtra;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

import static de.ottoextra.ailments.AilmentPlan.Effect.*;

/** Small, transparent, independently textured attachments. Never sample or replace the player's skin. */
final class AilmentFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final RenderLayer LAYER = RenderLayers.entityTranslucent(OttoExtra.id("textures/entity/leiden.png"));
    private static final ModelPart BANDAGE = box(0, 0, 4, 12, 4);
    private static final ModelPart RAGGED = box(16, 0, 4, 12, 4);
    private static final ModelPart BRUISE_MARK = box(32, 0, 4, 12, 4);
    private static final ModelPart SPOTS = box(48, 0, 4, 12, 4);
    private static final ModelPart FROST = box(16, 16, 4, 12, 4);
    private static final ModelPart MOTE = box(32, 16, 1, 1, 1);
    private static final ModelPart SHADE_HEAD = box(0, 32, 8, 8, 8);
    private static final ModelPart SHADE_BODY = box(32, 32, 8, 12, 4);
    private static final ModelPart CHEEKS = box(0, 48, 8, 8, 8);
    private static final OrderedText SMALL_Z = Text.literal("z").asOrderedText();
    private static final OrderedText LARGE_Z = Text.literal("Z").asOrderedText();

    AilmentFeature(PlayerEntityRenderer<?> renderer) {
        super(renderer);
    }

    private static ModelPart box(int u, int v, int width, int height, int depth) {
        return new ModelData().getRoot().addChild("overlay", ModelPartBuilder.create().uv(u, v)
                .cuboid(-width / 2f, -height / 2f, -depth / 2f, width, height, depth), ModelTransform.NONE)
                .createPart(64, 64);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float yaw, float pitch) {
        var f = state.getData(AilmentEffects.KEY);
        if (f == null) return;
        var model = getContextModel();
        var draw = new Draw(matrices, queue, light);
        boolean armored = !state.equippedChestStack.isEmpty();
        boolean slim = state.skinTextures.model() == PlayerSkinType.SLIM;
        float handWidth = slim ? 3 : 4;
        float handX = slim ? .5f : 1;
        float width = armored ? 4 : handWidth;
        float armX = armored ? 1 : handX;
        float pad = armored ? 2.18f : .68f;
        boolean wound = f.has(WOUND) || f.has(GANGRENE);
        if (wound) {
            draw.limb(model.rightArm, f.has(GANGRENE) ? RAGGED : BANDAGE, -armX, width, pad);
        }
        // The chestplate ends above the wrist. Keep skin marks on the actual arm beneath it.
        if (f.has(BRUISE)) {
            draw.limb(model.leftArm, BRUISE_MARK, handX, handWidth, .68f);
        }
        if (f.has(POX)) {
            draw.limb(model.rightArm, SPOTS, -handX, handWidth, .72f);
            if (state.equippedHeadStack.isEmpty() && state.headItemRenderState.isEmpty()
                    && state.wearingSkullType == null) {
                // Keep spots on the base layer so custom hair, masks and hats can cover them.
                draw.part(model.head, CHEEKS, 0, -4, 0, 1.012f, 1.01f, 1.012f, -1);
            }
        }
        if (f.has(DIRT)) {
            AilmentDirt.render(matrices, queue, light, model, state, f);
            if (f.variant(DIRT) == 2 && f.gesture() == DIRT) draw.fly(model.head, 0, -4, 6, f.time());
        }
        if (f.gesture() == GANGRENE) {
            if (f.variant(GANGRENE) == 2) {
                for (int i = 0; i < 2; i++) {
                    float t = (f.gestureTime() - 9 * i) / 30;
                    if (t <= 0 || t >= 1) continue;
                    draw.mote(model.rightArm, -armX - 2.9f - t, 3 - 6 * t, -2, .5f + .55f * t,
                            ((int) (145 * Math.sin(t * Math.PI)) << 24) | 0x94a477);
                }
            } else if (f.variant(GANGRENE) == 3) draw.fly(model.rightArm, -armX, 4, 3.8f, f.time());
        }
        if (f.variant(WOUND) == 2) {
            // A strip of loose linen on the outside of the wrapped arm.
            draw.part(model.rightArm, MOTE, -armX - (width + pad) / 2, 6, -.5f,
                    .4f, 4, 1.6f, 0xffb5a494);
        } else if (f.variant(WOUND) == 3) {
            draw.part(model.rightArm, BANDAGE, -armX, 7.3f, 0, (width + pad + .1f) / 4,
                    .54f, 1 + (pad + .1f) / 4, -1);
        }
        if (f.gesture() == POX || f.gesture() == STOMACH) {
            boolean cough = f.gesture() == POX;
            int variant = f.variant(f.gesture());
            if (variant == 2 && !state.touchingWater) {
                for (int i = 0; i < 2; i++) {
                    float t = (f.gestureTime() - 7 - i * 12) / 14;
                    if (t <= 0 || t >= 1) continue;
                    draw.mote(model.head, .5f - i, -1.5f + (cough ? -t : 3 * t), -5 - 4 * t,
                            cough ? 1 + 1.6f * t : .8f, ((int) (160 * (1 - t)) << 24) | (cough ? 0xe9e5d9 : 0x94a85d));
                }
            } else if (variant == 3 && state.equippedHeadStack.isEmpty()) {
                draw.part(model.head, MOTE, -3.2f, -6.5f + f.gestureTime() * .1f, -4.64f, .57f, 1, .45f,
                        ((int) (200 * f.amount()) << 24) | 0xa2e1ed);
            }
        }
        if (f.gesture() == DRUNK && f.variant(DRUNK) == 2) {
            for (int i = 0; i < 2; i++) {
                float t = (f.gestureTime() - 8 - i * 5) / 23;
                if (t > 0 && t < 1) draw.mote(model.head, 4 + 3 * t, -1 - 8 * t, -4, .75f + t,
                        ((int) (180 * (1 - t)) << 24) | 0xffdf99);
            }
        }
        if (f.has(COLD)) {
            float dy = armored ? -1.05f : -.31f;
            for (int side = -1; side <= 1; side += 2) {
                draw.part(side < 0 ? model.rightArm : model.leftArm, FROST, side * armX, 4 + dy, 0,
                        (width + pad + .08f) / 4, 1, (4 + pad + .08f) / 4, -1);
            }
            if (f.gesture() == COLD && !state.touchingWater) {
                if (f.variant(COLD) == 2) {
                    for (int i = 0; i < 4; i++) {
                        float t = (f.gestureTime() - 4 * i) / 28;
                        if (t <= 0 || t >= 1) continue;
                        draw.mote(null, (i % 2 == 0 ? 1 : -1) * (7 + 3 * t), -1 + 8 * t, -2 + i,
                                .68f, ((int) (210 * (1 - t)) << 24) | 0xe2e5e8);
                    }
                }
                float phase = f.variant(COLD) == 3 ? f.gestureTime() % 20 / 16 : (f.gestureTime() - 5) / 26;
                for (int i = 0; i < 3; i++) {
                    float t = phase - i * .12f;
                    if (t < 0 || t >= 1) continue;
                    int alpha = (int) (156 * (1 - t));
                    draw.mote(model.head, (i - 1) * .69f, -1.6f - 1.7f * t, -5 - 4.8f * t,
                            .8f + t, (alpha << 24) | 0xe2f7ff);
                }
            }
        }
        if (f.has(LICE)) {
            float radius = state.equippedHeadStack.isEmpty() ? (state.hatVisible ? 4.6f : 4.25f) : 5.2f;
            float activity = f.gesture() == LICE ? f.amount() : 0;
            // Keep two lice on the outline. Hair on the outer skin layer can cover the crown.
            for (int i = 0; i < 3; i++) {
                float phase = i * 2 + f.gestureTime() * .23f;
                float crawl = activity * (float) Math.sin(phase);
                float jump = f.variant(LICE) == 2 ? activity : 0;
                float x = i == 1 ? 1.4f + crawl : (i - 1) * (radius + 1.4f * jump);
                float y = i == 1 ? -4.18f - radius : -7.2f + i * .65f + .7f * crawl;
                float z = -2.6f + i + activity * (float) Math.cos(phase);
                draw.part(model.head, MOTE, x, y - jump * 1.8f, z, .77f, .62f, .86f, 0xff32251b);
            }
        }
        if (f.ghost() != null) draw.ghost(f.ghost());
        if (f.sleepVariant() != 0) draw.sleep(state.bodyYaw, f.sleepVariant(), f.sleepTime(), f.has(HAUNTING));
        if (f.flask() != null) {
            float side = f.freeArm() == Arm.RIGHT ? -1 : 1;
            if (f.variant(THIRST) == 3 && f.freeArm() != null) {
                draw.item(side < 0 ? model.rightArm : model.leftArm, f.flask(), side * armX / 16,
                        .61f, armored ? -.25f : -.19f, .38f, 0);
            } else {
                draw.item(model.body, f.flask(), side * 2.5f / 16, .69f, armored ? -.25f : -.19f, .41f, 0);
            }
        }
        if (f.die() != null) {
            boolean left = f.freeArm() == Arm.LEFT;
            boolean toss = f.gesture() == DICE && f.variant(DICE) == 2;
            float t = toss ? Math.clamp((f.gestureTime() - 9) / 22, 0, 1) : 0;
            float height = 4 * t * (1 - t);
            float spin = toss ? 12 + 720 * t : f.gesture() == DICE ? 12 + 180 * f.amount() : 12;
            draw.item(left ? model.leftArm : model.rightArm, f.die(), (left ? armX : -armX) / 16,
                    .58f - height * .38f, (armored ? -.25f : -.19f) - .45f * height, .25f, spin);
        }
    }

    private record Draw(MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        void fly(ModelPart anchor, float x, float y, float radius, float time) {
            float angle = time * .16f;
            float px = x + radius * (float) Math.cos(angle);
            float py = y + 1.3f * (float) Math.sin(angle * 2.5f);
            float pz = radius * (float) Math.sin(angle);
            mote(anchor, px, py, pz, .58f, 0xff2e271e);
            part(anchor, MOTE, px, py - .35f, pz, 1.07f, .22f, .5f, 0x99dbdbbf);
        }

        void ghost(AilmentPlan.Apparition ghost) {
            float t = ghost.phase();
            float side = ghost.side();
            float arc = (float) Math.sin(Math.PI * t);
            float x = side * (3 + 5 * arc);
            float y = -3 - 3 * arc;
            float alpha = ghost.alpha();
            float tilt = -side * 14 * arc;
            if (ghost.variant() == 2) {
                // Sweep from one shoulder to the other, rising above the head in the middle.
                x = side * 10 * (float) Math.cos(Math.PI * t);
                y = -4 - 9 * arc;
                tilt = 1.3f * x;
                for (int i = 1; i <= 3; i++) {
                    float earlier = Math.max(0, t - .055f * i);
                    mote(null, side * 10 * (float) Math.cos(Math.PI * earlier),
                            3 - 8 * (float) Math.sin(Math.PI * earlier) + i, 7,
                            1 - .15f * i, ((int) (alpha * (140 - 30 * i)) << 24) | 0x85e8ee);
                }
            } else if (ghost.variant() == 3) {
                // Eyes precede the silhouette. When it dissolves only the embers remain.
                x = side * 9;
                y = -5 - 2 * t;
                tilt = 0;
                float body = Math.clamp(Math.min((t - .22f) / .16f, (.72f - t) / .2f), 0f, 1f);
                for (int eye = -1; eye <= 1; eye += 2) {
                    part(null, MOTE, x + eye * 2, y - .5f, 2.85f, 1.65f, .8f, .45f,
                            ((int) (240 * alpha) << 24) | 0xb5ffff);
                }
                if (t > .53f) {
                    float drift = (t - .53f) * 2.1f;
                    for (int i = 0; i < 6; i++) {
                        float angle = i * 2.4f + drift * 2;
                        mote(null, x + (2 + 3 * drift) * (float) Math.sin(angle), y + 10 - 2 * i - 9 * drift,
                                6 + 2 * (float) Math.cos(angle), .85f - .4f * drift,
                                ((int) (190 * alpha * (1 - body)) << 24) | 0x98b7ef);
                    }
                }
                alpha *= body;
            }
            if (alpha < .02f) return;
            int tint = ((int) (155 * alpha) << 24) | 0xffffff;
            part(null, SHADE_BODY, x, y + 9, 7, 1.27f, 1, 1, tint);
            matrices.push();
            matrices.translate(x / 16, y / 16, 7 / 16f);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(tilt));
            part(null, SHADE_HEAD, 0, 0, 0, 1, 1, 1, tint);
            matrices.pop();
        }

        void sleep(float bodyYaw, int variant, float time, boolean haunted) {
            // Undo the standing player transform before applying the same billboard rotation as labels.
            matrices.push();
            matrices.translate(0, -.28f, 0);
            matrices.scale(-1, -1, 1);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(bodyYaw - 180));
            matrices.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
            int count = variant == 1 ? 3 : variant == 2 ? 1 : 2;
            for (int i = 0; i < count; i++) {
                float t = (time - 7 * i) / (variant == 2 ? 38 : variant == 3 ? 23 : 26);
                if (t <= 0 || t >= 1) continue;
                boolean large = variant == 2 || i == 1;
                float fade = Math.min(1, Math.min(t * 5, (1 - t) * 4));
                float size = (large ? .028f : .021f) * (.8f + .35f * t);
                float side = variant == 2 ? -1 : 1;
                matrices.push();
                // Reserve the ghost's space for the whole gesture, including its invisible phase.
                matrices.translate(side * ((haunted ? .9f : .42f) + .55f * t), .02f + .81f * t, 0);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (9 - 18 * t)));
                matrices.scale(size, -size, size);
                int color = ((int) (245 * fade) << 24) | (large ? 0xf3fbff : 0xbbe8ff);
                queue.submitText(matrices, -2.5f, -4, large ? LARGE_Z : SMALL_Z, true,
                        TextRenderer.TextLayerType.NORMAL, LightmapTextureManager.MAX_LIGHT_COORDINATE, color, 0, 0);
                matrices.pop();
            }
            matrices.pop();
        }

        void item(ModelPart anchor, ItemRenderState item, float x, float y, float z, float size, float angle) {
            if (!anchor.visible || anchor.hidden || item.isEmpty()) return;
            matrices.push();
            anchor.applyTransform(matrices);
            matrices.translate(x, y, z);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180));
            if (angle != 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
            matrices.scale(size, size, size);
            item.render(matrices, queue, light, OverlayTexture.DEFAULT_UV, 0);
            matrices.pop();
        }

        void limb(ModelPart anchor, ModelPart part, float x, float width, float padding) {
            part(anchor, part, x, 4, 0, (width + padding) / 4, 1, 1 + padding / 4, -1);
        }

        void mote(ModelPart anchor, float x, float y, float z, float size, int tint) {
            part(anchor, MOTE, x, y, z, size, size, size, tint);
        }

        void part(ModelPart anchor, ModelPart part, float x, float y, float z,
                  float sx, float sy, float sz, int tint) {
            if (anchor != null && (!anchor.visible || anchor.hidden)) return;
            matrices.push();
            if (anchor != null) anchor.applyTransform(matrices);
            matrices.translate(x / 16, y / 16, z / 16);
            matrices.scale(sx, sy, sz);
            queue.submitModelPart(part, matrices, LAYER, light, OverlayTexture.DEFAULT_UV, null, tint, null);
            matrices.pop();
        }
    }
}
