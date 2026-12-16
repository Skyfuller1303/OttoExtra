package de.ottoextra.ailments;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import static de.ottoextra.ailments.AilmentPlan.Effect.DIRT;

/** Use actual resource-pack terrain, including its shading and grain, on attached geometry. */
final class AilmentDirt {
    private static final RenderLayer EARTH = terrain("dirt");
    private static final RenderLayer GRAVELLY = terrain("coarse_dirt");
    private static final RenderLayer PATH = terrain("dirt_path_top");
    private static final ModelPart LEFT = splashes(false);
    private static final ModelPart RIGHT = splashes(true);
    private static final ModelPart FLECK = bake(ModelPartBuilder.create().uv(4, 5)
            .cuboid(-.5f, -.5f, -.5f, 1, 1, 1));

    private AilmentDirt() {}

    private static RenderLayer terrain(String name) {
        return RenderLayers.entityCutout(Identifier.ofVanilla("textures/block/" + name + ".png"));
    }

    private static ModelPart bake(ModelPartBuilder builder) {
        return new ModelData().getRoot().addChild("soil", builder, ModelTransform.NONE).createPart(16, 16);
    }

    private static ModelPart splashes(boolean right) {
        // Leg coordinates are in sixteenths. Stagger the edges on the two boots.
        float x = right ? -2 : 1;
        return bake(ModelPartBuilder.create()
                .uv(0, 4).cuboid(-2, 10.8f, -2, 4, 1, 4)
                .uv(1, 2).cuboid(x, 8.8f, -2, 1, 2, 2)
                .uv(2, 8).cuboid(-x - 1, 9.8f, 0, 1, 1, 2)
                .uv(4, 4).cuboid(right ? 0 : -2, 9.8f, -2, 2, 1, 1)
                .uv(7, 5).cuboid(right ? 1 : -2, 7.6f, -2, 1, 1, 1)
                .uv(4, 7).cuboid(x, 8.8f, 1, 1, 2, 1)
                .uv(0, 9).cuboid(right ? 0 : -1, 7, 1, 1, 1, 1));
    }

    static void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityModel model, PlayerEntityRenderState state, AilmentEffects.Frame f) {
        int variant = f.variant(DIRT);
        RenderLayer layer = variant == 3 ? PATH : variant == 2 ? GRAVELLY : EARTH;
        float width = !state.equippedFeetStack.isEmpty() ? 1.54f : !state.equippedLegsStack.isEmpty() ? 1.3f : 1.16f;
        for (int side = -1; side <= 1; side += 2) {
            ModelPart leg = side == 1 ? model.leftLeg : model.rightLeg;
            if (!leg.visible || leg.hidden) continue;
            matrices.push();
            leg.applyTransform(matrices);
            matrices.scale(width, 1, width);
            queue.submitModelPart(side == 1 ? LEFT : RIGHT, matrices, layer, light, OverlayTexture.DEFAULT_UV, null);
            matrices.pop();
        }
        if (f.gesture() != DIRT || state.touchingWater || variant == 2) return;
        int count = variant == 3 ? 4 : 2;
        for (int i = 0; i < count; i++) {
            float t = (f.gestureTime() - 9 - i * 3) / 17;
            if (t <= 0 || t >= 1) continue;
            float side = i % 2 == 0 ? 1 : -1;
            float y = variant == 1 ? 12 + 11 * t * t : 23 - 3 * (float) Math.sin(Math.PI * t);
            float size = (1 - t) * (variant == 3 ? 1.25f : .95f);
            matrices.push();
            matrices.translate(side * (3 + 3 * t) / 16, y / 16, -.25f);
            matrices.scale(size, size, size);
            queue.submitModelPart(FLECK, matrices, layer, light, OverlayTexture.DEFAULT_UV, null);
            matrices.pop();
        }
    }
}
