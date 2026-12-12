package de.ottoextra.ailments;

import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Arm;

import static de.ottoextra.ailments.AilmentPlan.Effect.*;

/** Small additive idle gestures for the client-side ailment display. */
final class AilmentPoses {

    private AilmentPoses() {
    }

    static void apply(PlayerEntityModel model, PlayerEntityRenderState state, AilmentEffects.Frame f) {
        float amount = f.amount();
        float t = f.gestureTime();

        // Brief landing/sprint reactions must not move the head during an unrelated gesture.
        if (f.gesture() == null) {
            model.head.pitch += .05f * f.reaction();
            if (f.ghost() != null && f.ghost().variant() == 1) {
                model.head.yaw += .05f * f.ghost().side() * f.ghost().alpha();
            }
            return;
        }

        var gesture = f.gesture();
        int variant = f.variant(gesture);
        switch (gesture) {
            case TIRED -> tired(model, state, f, amount);
            case WOUND -> wound(model, state, f, amount, t, variant);
            case GANGRENE -> gangrene(model, state, f, amount, t, variant);
            case POX -> pox(model, state, f, amount, t, variant);
            case COLD -> cold(model, state, f, amount, t, variant);
            case BRUISE -> bruise(model, state, f, amount, t, variant);
            case LICE -> lice(model, state, f, amount, t, variant);
            case DIRT -> dirt(model, state, f, amount, t, variant);
            case STOMACH -> stomach(model, state, f, amount, t, variant);
            case DRUNK -> drunk(model, state, f, amount, t, variant);
            case THIRST -> thirst(model, state, f, amount, t, variant);
            case DICE -> dice(model, state, f, amount, t, variant);
            default -> { }
        }
    }

    private static void tired(PlayerEntityModel model, PlayerEntityRenderState state, AilmentEffects.Frame f, float amount) {
        switch (f.sleepVariant()) {
            case 1 -> {
                model.head.pitch += .24f * amount;
                model.head.roll += .06f * amount;
            }
            case 2 -> model.head.pitch -= .16f * amount;
            case 3 -> {
                float t = f.sleepTime();
                float nod = Math.min(1, Math.min(t / 23, (31 - t) / 5));
                model.head.pitch += .37f * Math.max(0, nod)
                        - .08f * (float) Math.sin(Math.max(0, t - 31) * Math.PI / 9);
                model.head.roll -= .09f * amount;
            }
        }
        if (f.sleepVariant() == 2) {
            Arm arm = freeArm(f, state, TIRED);
            reachHead(model, arm, amount, 2.03f, .56f);
        }
    }

    private static void wound(PlayerEntityModel model, PlayerEntityRenderState state,
                              AilmentEffects.Frame f, float amount, float t, int variant) {
        Arm left = available(state, f, Arm.LEFT) ? Arm.LEFT : null;
        model.body.pitch += (variant == 2 ? -.025f : .035f) * amount;
        if (variant == 1) {
            // Guard the bandaged right arm with the free left hand.
            model.head.pitch += .035f * amount;
            setArm(model, left, amount, -.76f, -.34f, .48f);
        } else if (variant == 2) {
            // Slow breath, shoulders easing back before settling.
            float breath = (float) Math.sin(Math.PI * t / 40);
            model.head.pitch -= .025f * amount * breath;
            setArm(model, left, amount, -.22f * breath, -.08f, .20f * breath);
        } else {
            model.head.pitch += .06f * amount;
            setArm(model, left, amount, -.48f, -.52f, .34f);
        }
    }

    private static void gangrene(PlayerEntityModel model, PlayerEntityRenderState state,
                                 AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            model.body.pitch += .13f * amount;
            model.head.pitch += .18f * amount;
            setArm(model, freeArm(f, state, GANGRENE), amount, -.72f, -.18f, .48f);
        } else if (variant == 2) {
            float shake = (float) Math.sin(t * 1.8);
            model.body.pitch += .025f * amount;
            model.body.roll += .024f * amount * shake;
            model.head.roll += .052f * amount * shake;
            tremble(model, freeArm(f, state, GANGRENE), amount, t, .04f);
        } else {
            model.body.roll += .065f * amount;
            model.head.roll -= .045f * amount;
            model.head.pitch += .07f * amount;
            setArm(model, freeArm(f, state, GANGRENE), amount, -.26f, .12f, -.16f);
        }
    }

    private static void pox(PlayerEntityModel model, PlayerEntityRenderState state,
                            AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            float shake = (float) Math.sin(t * 1.55);
            model.body.roll += .018f * amount * shake;
            model.head.roll += .045f * amount * shake;
            tremble(model, freeArm(f, state, POX), amount, t, .035f);
        } else if (variant == 2) {
            float cough = Math.max(bump(t, 7, 10, 13), bump(t, 18, 21, 24));
            model.body.pitch += .10f * amount * cough;
            model.head.pitch += .20f * amount * cough;
            setArm(model, freeArm(f, state, POX), amount * cough, -.48f, -.22f, .35f);
        } else {
            model.body.pitch += .018f * amount;
            model.head.pitch -= .045f * amount;
            reachHead(model, freeArm(f, state, POX), amount, 1.88f, .42f);
        }
    }

    private static void cold(PlayerEntityModel model, PlayerEntityRenderState state,
                            AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            model.body.pitch += .035f * amount;
            bothArms(model, state, f, amount, -.66f, .44f);
        } else if (variant == 2) {
            float shake = (float) Math.sin(t * 2.0);
            model.body.roll += .026f * amount * shake;
            model.head.roll += .045f * amount * shake;
            tremble(model, freeArm(f, state, COLD), amount, t, .05f);
        } else {
            model.body.pitch += .05f * amount;
            model.head.pitch += .08f * amount;
            bothArms(model, state, f, amount, -1.12f, .62f);
        }
    }

    private static void bruise(PlayerEntityModel model, PlayerEntityRenderState state,
                              AilmentEffects.Frame f, float amount, float t, int variant) {
        Arm left = available(state, f, Arm.LEFT) ? Arm.LEFT : null;
        if (variant == 1) {
            model.body.roll -= .035f * amount;
            setArm(model, left, amount, -.30f, .12f, .48f);
        } else if (variant == 2) {
            float lift = Math.min(1, t / 28);
            model.body.roll -= .025f * amount * lift;
            setArm(model, left, amount * lift, -.72f, .12f, .38f);
        } else {
            float brace = bump(t, 4, 11, 23);
            model.body.pitch += .095f * amount * brace;
            model.head.pitch += .075f * amount * brace;
            setArm(model, left, amount * brace, -1.05f, -.20f, .28f);
        }
    }

    private static void lice(PlayerEntityModel model, PlayerEntityRenderState state,
                            AilmentEffects.Frame f, float amount, float t, int variant) {
        Arm arm = freeArm(f, state, LICE);
        if (variant == 1) {
            model.head.roll += .07f * amount;
            reachHead(model, arm, amount, 2.18f, .52f);
        } else if (variant == 2) {
            float shake = (float) Math.sin(t * 1.4);
            model.head.yaw += .14f * amount * shake;
            model.head.roll += .03f * amount * shake;
            setArm(model, arm, amount, -.18f, .12f, -.10f);
        } else {
            model.head.pitch -= .05f * amount;
            reachHead(model, arm, amount, 1.72f, .72f);
            var part = armPart(model, arm);
            if (part != null) part.yaw += (arm == Arm.LEFT ? -1 : 1) * .10f * amount
                    * (float) Math.sin(t * Math.PI / 12);
        }
    }

    private static void dirt(PlayerEntityModel model, PlayerEntityRenderState state,
                            AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            model.body.roll += .025f * amount * (float) Math.sin(t * .7f);
            bothArms(model, state, f, amount, -.51f + .2f * (float) Math.cos(t * .68f), .37f);
        } else if (variant == 2) {
            model.head.roll -= .04f * amount;
            reachHead(model, freeArm(f, state, DIRT), amount, 1.62f, .48f);
            var arm = armPart(model, freeArm(f, state, DIRT));
            if (arm != null) arm.yaw += (arm == model.leftArm ? -1 : 1) * .55f * amount
                    * (float) Math.sin(t * Math.PI / 10);
        } else {
            model.body.pitch += .115f * amount;
            model.head.pitch += .16f * amount;
            var arm = armPart(model, freeArm(f, state, DIRT));
            if (arm != null) {
                arm.pitch -= .18f * amount;
                arm.roll += (arm == model.leftArm ? 1 : -1) * .14f * amount;
            }
        }
    }

    private static void stomach(PlayerEntityModel model, PlayerEntityRenderState state,
                               AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            model.body.pitch += .035f * amount;
            setArm(model, freeArm(f, state, STOMACH), amount, -.68f, -.12f, .40f);
        } else if (variant == 2) {
            float gag = Math.max(bump(t, 8, 11, 14), bump(t, 20, 23, 26));
            model.body.pitch += .11f * amount * gag;
            model.head.pitch += .19f * amount * gag;
            setArm(model, freeArm(f, state, STOMACH), amount, -.58f, -.16f, .36f);
        } else {
            model.body.pitch += .17f * amount;
            model.head.pitch += .09f * amount;
            setArm(model, freeArm(f, state, STOMACH), amount, -.82f, -.22f, .46f);
        }
    }

    private static void drunk(PlayerEntityModel model, PlayerEntityRenderState state,
                             AilmentEffects.Frame f, float amount, float t, int variant) {
        if (variant == 1) {
            float sway = .055f * amount * (float) Math.sin(t * .18f);
            model.body.roll += sway;
            model.head.roll -= sway * .8f;
            model.head.pitch -= .035f * amount;
        } else if (variant == 2) {
            float hiccup = Math.max(bump(t, 9, 12, 15), bump(t, 23, 26, 29));
            model.body.pitch -= .025f * amount * hiccup;
            model.head.pitch -= .17f * amount * hiccup;
            setArm(model, freeArm(f, state, DRUNK), amount * hiccup, -.22f, .04f, .16f);
        } else {
            float side = (float) Math.sin(t * .16f);
            model.body.roll += side * .11f * amount;
            model.head.roll -= side * .075f * amount;
            setArm(model, freeArm(f, state, DRUNK), amount, -.28f, side * .18f, -side * .22f);
        }
    }

    private static void thirst(PlayerEntityModel model, PlayerEntityRenderState state,
                              AilmentEffects.Frame f, float amount, float t, int variant) {
        Arm arm = freeArm(f, state, THIRST);
        if (variant == 1) {
            model.head.pitch += .025f * amount;
            setArm(model, arm, amount, -.42f, -.34f, .34f);
        } else if (variant == 2) {
            tremble(model, arm, amount, t, .055f);
        } else {
            model.head.pitch -= .06f * amount;
            reachHead(model, arm, amount, 1.38f, .26f);
        }
    }

    private static void dice(PlayerEntityModel model, PlayerEntityRenderState state,
                            AilmentEffects.Frame f, float amount, float t, int variant) {
        Arm arm = freeArm(f, state, DICE);
        if (variant == 1) {
            setArm(model, arm, amount, -.92f, .08f, .28f);
            tremble(model, arm, amount, t, .075f);
        } else if (variant == 2) {
            model.body.pitch -= .025f * amount;
            setArm(model, arm, amount, -1.02f, .12f, -.20f);
            var part = armPart(model, arm);
            if (part != null) part.roll += (arm == Arm.LEFT ? 1 : -1) * .12f * amount
                    * (float) Math.sin(t * Math.PI / 10);
        } else {
            float shake = Math.max(bump(t, 6, 9, 12), bump(t, 19, 22, 25));
            setArm(model, arm, amount, -.82f, .06f, .24f);
            tremble(model, arm, amount * shake, t, .09f);
        }
    }

    private static void bothArms(PlayerEntityModel model, PlayerEntityRenderState state,
                                 AilmentEffects.Frame f, float amount, float pitch, float roll) {
        if (available(state, f, Arm.LEFT)) setArm(model, Arm.LEFT, amount, pitch, .18f, roll);
        if (available(state, f, Arm.RIGHT)) setArm(model, Arm.RIGHT, amount, pitch, .18f, roll);
    }

    private static void reachHead(PlayerEntityModel model, Arm arm, float amount, float pitch, float yaw) {
        setArm(model, arm, amount, -pitch, yaw, 0);
    }

    private static void tremble(PlayerEntityModel model, Arm arm, float amount, float t, float size) {
        var part = armPart(model, arm);
        if (part == null) return;
        float shake = (float) Math.sin(t * 2.3f);
        part.pitch -= size * amount * shake;
        part.roll += (arm == Arm.LEFT ? 1 : -1) * size * .72f * amount * shake;
    }

    private static void setArm(PlayerEntityModel model, Arm arm, float amount,
                               float pitch, float yaw, float roll) {
        var part = armPart(model, arm);
        if (part == null) return;
        float side = arm == Arm.LEFT ? 1 : -1;
        part.pitch += pitch * amount;
        part.yaw += yaw * side * amount;
        part.roll += roll * side * amount;
    }

    private static Arm freeArm(AilmentEffects.Frame f, PlayerEntityRenderState state,
                               AilmentPlan.Effect gesture) {
        Arm arm = f.freeArm();
        if (arm == null || gesture == DICE) return arm;
        if (available(state, f, arm)) return arm;
        return available(state, f, arm.getOpposite()) ? arm.getOpposite() : null;
    }

    private static boolean available(PlayerEntityRenderState state, AilmentEffects.Frame f, Arm arm) {
        if (!state.getItemStackForArm(arm).isEmpty()) return false;
        if (arm != f.freeArm()) return true;
        return f.die() == null;
    }

    private static net.minecraft.client.model.ModelPart armPart(PlayerEntityModel model, Arm arm) {
        if (arm == null) return null;
        return arm == Arm.LEFT ? model.leftArm : model.rightArm;
    }

    private static float bump(float t, float start, float peak, float end) {
        if (t <= start || t >= end) return 0;
        return t < peak ? (t - start) / (peak - start) : (end - t) / (end - peak);
    }
}
