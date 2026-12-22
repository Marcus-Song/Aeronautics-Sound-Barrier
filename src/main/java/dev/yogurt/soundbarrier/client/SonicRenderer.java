package dev.yogurt.soundbarrier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.yogurt.soundbarrier.SoundBarrier;
import dev.yogurt.soundbarrier.SonicConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Textured meshes instead of particles (the approach ProjecT MACH uses): a vapour cone billboard and collar
 * near Mach 1, a Mach cone while supersonic, and expanding shock rings when the barrier breaks.
 */
@EventBusSubscriber(modid = SoundBarrier.MOD_ID, value = Dist.CLIENT)
public final class SonicRenderer {
    private SonicRenderer() {}

    private static final ResourceLocation VAPOR = tex("vapor_cone");
    private static final ResourceLocation CONE = tex("shock_cone");
    private static final ResourceLocation RING = tex("shockwave_ring");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final double MAX_RENDER_DIST = 768;

    private static ResourceLocation tex(String n) {
        return ResourceLocation.fromNamespaceAndPath(SoundBarrier.MOD_ID, "textures/effect/" + n + ".png");
    }

    /** A shock ring left in the world where the structure broke the barrier. */
    record Shock(Vec3 origin, Vec3 axis, double r0, double r1, float startTick, float lifeTicks) {}

    static final List<Shock> SHOCKS = new ArrayList<>();
    private static boolean failed;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (failed || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (!SonicConfig.PARTICLES.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            render(event, mc);
        } catch (Throwable t) {
            failed = true;
            SoundBarrier.LOG.error("Sonic boom renderer disabled after an error", t);
        }
    }

    private static void render(RenderLevelStageEvent event, Minecraft mc) {
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float now = SonicTracker.tick() + pt;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        Matrix4f m = ps.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        double density = SonicConfig.PARTICLE_DENSITY.get();

        // --- vapour cone + collar (near Mach 1) ------------------------------------------------------
        if (SonicConfig.VAPOR_CONE.get()) {
            RenderType vaporType = RenderType.entityTranslucentEmissive(VAPOR, false);
            RenderType ringType = RenderType.entityTranslucentEmissive(RING, false);
            VertexConsumer vc = buffers.getBuffer(vaporType);
            List<ShipState> collars = new ArrayList<>();
            for (ShipState s : SonicTracker.ships()) {
                float a = lerp(s.prevVapor, s.vapor, pt);
                if (a < 0.01f || !s.active) continue;
                Vec3 c = lerp(s.prevCenter, s.center, pt);
                if (c.distanceTo(cam) > MAX_RENDER_DIST) continue;
                Vec3 axis = s.dir.scale(-1);                 // apex -> tail
                Vec3 apex = c.add(s.dir.scale(s.halfLen * 1.05));
                double len = s.halfLen * 2.3;
                double half = s.crossR * 1.35;
                Vec3 tail = apex.add(axis.scale(len));
                Vec3 toCam = cam.subtract(apex.add(tail).scale(0.5)).normalize();
                Vec3 w = axis.cross(toCam);
                if (w.lengthSqr() < 1e-6) w = perpendicular(axis);
                w = w.normalize().scale(half);
                int alpha = clampAlpha(a * 0.85 * density);
                // texture: apex at u=1 (right edge), widening towards u=0
                quad(vc, m, cam,
                        apex.subtract(w), 1f, 1f,
                        apex.add(w), 1f, 0f,
                        tail.add(w), 0f, 0f,
                        tail.subtract(w), 0f, 1f, alpha);
                collars.add(s);
            }
            buffers.endBatch(vaporType);

            // head-on the billboard disappears, so a faint collar ring covers that view
            VertexConsumer rc = buffers.getBuffer(ringType);
            for (ShipState s : collars) {
                float a = lerp(s.prevVapor, s.vapor, pt);
                Vec3 c = lerp(s.prevCenter, s.center, pt);
                Vec3 at = c.subtract(s.dir.scale(s.halfLen * 0.2));
                Vec3 view = cam.subtract(at).normalize();
                float headOn = (float) Math.abs(view.dot(s.dir));
                int alpha = clampAlpha(a * 0.55 * headOn * density);
                if (alpha < 3) continue;
                disc(rc, m, cam, at, s.dir, s.crossR * 1.5, alpha);
            }
            buffers.endBatch(ringType);
        }

        // --- Mach cone while supersonic -------------------------------------------------------------
        {
            RenderType coneType = RenderType.entityTranslucentEmissive(CONE, false);
            VertexConsumer vc = buffers.getBuffer(coneType);
            for (ShipState s : SonicTracker.ships()) {
                float a = lerp(s.prevCone, s.cone, pt);
                if (a < 0.01f || !s.active) continue;
                Vec3 c = lerp(s.prevCenter, s.center, pt);
                if (c.distanceTo(cam) > MAX_RENDER_DIST) continue;
                double mach = Math.max(1.0, s.mach);
                double halfAngle = Math.max(Math.toRadians(14), Math.min(Math.toRadians(65), Math.asin(1.0 / mach)));
                Vec3 apex = c.add(s.dir.scale(s.halfLen * 1.02));
                double len = s.halfLen * 2.2;
                double baseR = Math.min(len * Math.tan(halfAngle), s.crossR * 2.5);
                cone(vc, m, cam, apex, s.dir.scale(-1), len, baseR, clampAlpha(a * 0.45 * density));
            }
            buffers.endBatch(coneType);
        }

        // --- shock rings ----------------------------------------------------------------------------
        if (SonicConfig.SHOCK_RING.get() && !SHOCKS.isEmpty()) {
            RenderType ringType = RenderType.entityTranslucentEmissive(RING, false);
            VertexConsumer vc = buffers.getBuffer(ringType);
            Iterator<Shock> it = SHOCKS.iterator();
            while (it.hasNext()) {
                Shock sh = it.next();
                float t = (now - sh.startTick()) / sh.lifeTicks();
                if (t >= 1f || t < -1f) {
                    it.remove();
                    continue;
                }
                if (t < 0) continue;
                double ease = 1 - Math.pow(1 - t, 3);
                double r = sh.r0() + (sh.r1() - sh.r0()) * ease;
                float fade = (float) Math.pow(1 - t, 1.4);
                // the ring across the flight path
                disc(vc, m, cam, sh.origin(), sh.axis(), r, clampAlpha(fade * 0.9 * density));
                // a camera-facing copy so it still reads when seen edge-on
                Vec3 view = cam.subtract(sh.origin()).normalize();
                float edge = 1f - (float) Math.abs(view.dot(sh.axis()));
                disc(vc, m, cam, sh.origin(), view, r * 0.8, clampAlpha(fade * 0.45 * edge * density));
                // bright core flash for the first moments
                if (t < 0.18f) {
                    float flash = 1f - t / 0.18f;
                    disc(vc, m, cam, sh.origin(), view, sh.r0() * (0.6 + 1.2 * t / 0.18), clampAlpha(flash * density));
                }
            }
            buffers.endBatch(ringType);
        }

        ps.popPose();
    }

    // ----------------------------------------------------------------------------------------------

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return a.add(b.subtract(a).scale(t));
    }

    private static int clampAlpha(double a) {
        return (int) Math.max(0, Math.min(255, a * 255));
    }

    private static Vec3 perpendicular(Vec3 n) {
        Vec3 up = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        return n.cross(up).normalize();
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float u, float v, int alpha) {
        vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(0, 1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 cam,
                             Vec3 a, float ua, float va, Vec3 b, float ub, float vb,
                             Vec3 c, float uc, float vcc, Vec3 d, float ud, float vd, int alpha) {
        if (alpha <= 0) return;
        vertex(vc, m, cam, a, ua, va, alpha);
        vertex(vc, m, cam, b, ub, vb, alpha);
        vertex(vc, m, cam, c, uc, vcc, alpha);
        vertex(vc, m, cam, d, ud, vd, alpha);
    }

    /** Square textured with the full image, lying in the plane perpendicular to {@code normal}. */
    private static void disc(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 center, Vec3 normal, double r, int alpha) {
        if (alpha <= 0) return;
        Vec3 a = perpendicular(normal).scale(r);
        Vec3 b = normal.cross(a.normalize()).normalize().scale(r);
        quad(vc, m, cam,
                center.subtract(a).subtract(b), 0f, 0f,
                center.add(a).subtract(b), 1f, 0f,
                center.add(a).add(b), 1f, 1f,
                center.subtract(a).add(b), 0f, 1f, alpha);
    }

    /** Open cone from {@code apex} along {@code axis}; texture v runs from apex (0) to base (1). */
    private static void cone(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 apex, Vec3 axis, double len, double baseR, int alpha) {
        if (alpha <= 0) return;
        final int seg = 24;
        Vec3 a = perpendicular(axis);
        Vec3 b = axis.cross(a).normalize();
        Vec3 base = apex.add(axis.scale(len));
        for (int i = 0; i < seg; i++) {
            double t0 = i * Math.PI * 2 / seg, t1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = base.add(a.scale(Math.cos(t0) * baseR)).add(b.scale(Math.sin(t0) * baseR));
            Vec3 p1 = base.add(a.scale(Math.cos(t1) * baseR)).add(b.scale(Math.sin(t1) * baseR));
            float u0 = i / (float) seg, u1 = (i + 1) / (float) seg;
            quad(vc, m, cam, apex, u0, 0f, apex, u1, 0f, p1, u1, 1f, p0, u0, 1f, alpha);
        }
    }
}
