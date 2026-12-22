package dev.yogurt.soundbarrier.client;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.yogurt.soundbarrier.SoundBarrier;
import dev.yogurt.soundbarrier.SonicConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Measures the speed of every visible physics structure each client tick and fires the effects. */
@EventBusSubscriber(modid = SoundBarrier.MOD_ID, value = Dist.CLIENT)
public final class SonicTracker {
    private SonicTracker() {}

    /** How long the wind and the shake of one breakthrough last. */
    private static final int AFTERMATH_TICKS = 160; // 8 s

    private static final Map<UUID, ShipState> SHIPS = new HashMap<>();
    private static final List<PendingBoom> PENDING = new ArrayList<>();
    private static long tick;
    private static boolean failed;

    // camera shake: one envelope per breakthrough, no continuous buzz
    private static double shakePeak;
    private static long shakeStart = -100000;

    private record PendingBoom(long at, SoundEvent sound, Vec3 from, float volume) {}

    static long tick() {
        return tick;
    }

    static Collection<ShipState> ships() {
        return SHIPS.values();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (failed) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.isPaused()) return;
        try {
            tick++;
            update(level, player);
        } catch (Throwable t) {
            failed = true;
            SoundBarrier.LOG.error("Sonic boom tracker disabled after an error", t);
        }
    }

    private static void update(ClientLevel level, LocalPlayer player) {
        ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) return;

        double c = SonicConfig.soundSpeedPerTick();
        double start = SonicConfig.TRANSONIC_START.get();
        double minSize = SonicConfig.MIN_STRUCTURE_SIZE.get();
        Vec3 eye = player.getEyePosition();
        SubLevel riding = null;
        try {
            riding = Sable.HELPER.getTrackingOrVehicleSubLevel(player);
        } catch (Throwable ignored) {
        }
        ShipState ridingState = null;

        for (ClientSubLevel sub : container.getAllSubLevels()) {
            if (sub.isRemoved()) continue;
            UUID id = sub.getUniqueId();
            if (id == null) continue;
            boolean isNew = !SHIPS.containsKey(id);
            ShipState s = SHIPS.computeIfAbsent(id, k -> new ShipState());
            s.seenTick = tick;

            Vector3dc p = sub.logicalPose().position();
            Vec3 pos = new Vec3(p.x(), p.y(), p.z());
            BoundingBox3dc bb = sub.boundingBox();
            // true size: the structure's own block bounds in its local (plot) frame
            var lb = sub.getPlot().getBoundingBox();
            Pose3dc pose = sub.logicalPose();
            Vector3d localCenter = new Vector3d((lb.minX() + lb.maxX() + 1) * 0.5, (lb.minY() + lb.maxY() + 1) * 0.5, (lb.minZ() + lb.maxZ() + 1) * 0.5);
            Vector3d wc = pose.transformPosition(localCenter, new Vector3d());
            Vec3 center = new Vec3(wc.x, wc.y, wc.z);
            s.prevCenter = isNew ? center : s.center;
            s.center = center;
            Vector3dc sc = pose.scale();
            s.lx = (lb.maxX() + 1 - lb.minX()) * 0.5 * Math.abs(sc.x());
            s.ly = (lb.maxY() + 1 - lb.minY()) * 0.5 * Math.abs(sc.y());
            s.lz = (lb.maxZ() + 1 - lb.minZ()) * 0.5 * Math.abs(sc.z());
            s.radius = Math.max(1.0, Math.sqrt(s.lx * s.lx + s.ly * s.ly + s.lz * s.lz));
            s.active = 2 * Math.max(s.lx, Math.max(s.ly, s.lz)) >= minSize;

            // Speed over a sliding window: the client pose does not move by the same amount every tick
            // (network snapshots, lag), and a per-tick reading can momentarily drop to zero.
            if (s.lastPos != null && pos.distanceToSqr(s.lastPos) > 400 * 400) { s.history.clear(); s.boomArmed = false; s.slowTicks = 0; } // teleport / reload
            s.lastPos = pos;
            s.history.addLast(pos);
            while (s.history.size() > ShipState.WINDOW + 1) s.history.removeFirst();
            if (s.history.size() >= 3) {
                Vec3 raw = pos.subtract(s.history.peekFirst()).scale(1.0 / (s.history.size() - 1));
                s.velocity = s.velocity.scale(0.6).add(raw.scale(0.4));
            }

            double speed = s.velocity.length();
            double prevMach = s.mach;
            s.mach = s.active ? speed / c : 0;
            if (speed > 1e-3) {
                Vec3 nd = s.velocity.scale(1.0 / speed);
                s.dir = s.dir.scale(0.7).add(nd.scale(0.3)).normalize();
            }

            Vector3d ld = pose.transformNormalInverse(new Vector3d(s.dir.x, s.dir.y, s.dir.z), new Vector3d());
            if (ld.lengthSquared() > 1e-9) ld.normalize();
            double ax = Math.abs(ld.x), ay = Math.abs(ld.y), az = Math.abs(ld.z);
            double scale = SonicConfig.EFFECT_SCALE.get();
            s.halfLen = Math.max(0.5, ax * s.lx + ay * s.ly + az * s.lz) * scale;
            double px = s.lx * Math.sqrt(Math.max(0, 1 - ax * ax));
            double py = s.ly * Math.sqrt(Math.max(0, 1 - ay * ay));
            double pz = s.lz * Math.sqrt(Math.max(0, 1 - az * az));
            double big = Math.max(px, Math.max(py, pz));
            double mid = px + py + pz - big - Math.min(px, Math.min(py, pz));
            // between fuselage and wingspan: geometric mean of the two cross extents
            s.crossR = Math.max(0.75, Math.sqrt(big * Math.max(mid, big * 0.2))) * scale;

            // effect intensities (eased so they never pop)
            s.prevVapor = s.vapor;
            s.prevCone = s.cone;
            float vaporTarget = 0f;
            if (s.mach >= start) {
                vaporTarget = (float) (s.mach < 1.0 ? (s.mach - start) / (1.0 - start) : Math.max(0, 1.0 - (s.mach - 1.0) / 0.4));
            }
            float coneTarget = s.mach >= 1.0 ? (float) Math.min(1.0, 0.6 + (s.mach - 1.0)) : 0f;
            s.vapor += (vaporTarget - s.vapor) * 0.15f;
            s.cone += (coneTarget - s.cone) * 0.12f;

            if (!s.active) continue;

            boolean onboard = sub == riding || bb.expand(2.5, new BoundingBox3d()).contains(eye.x, eye.y, eye.z);
            // speed readout only while sitting in a seat of this structure
            if (sub == riding && player.getVehicle() != null) ridingState = s;
            double dist = Math.max(0, eye.distanceTo(s.center) - s.halfLen);

            // --- breaking the barrier: once, then silent until the craft slows down again ----------
            // re-arm only after the craft has really slowed down: below the transonic start for 2 s
            s.slowTicks = s.mach < start ? s.slowTicks + 1 : 0;
            if (s.slowTicks >= 40) s.boomArmed = true;
            if (!s.supersonic && s.mach >= 1.0 && prevMach > 0) {
                s.supersonic = true;
                if (s.boomArmed) {
                    s.boomArmed = false;
                    s.lastPassTick = tick;
                    addShock(s);
                    if (onboard || dist < 16) {
                        SonicSounds.playBoom(SonicSounds.boomClose(), s.center, 0, 1.6f);
                        if (onboard) SonicSounds.playWindOnce(AFTERMATH_TICKS);
                        shake(1.0);
                    } else {
                        scheduleBoom(SonicSounds.boomForDistance(dist), s.center, dist, 1.4f);
                    }
                }
            } else if (s.supersonic) {
                s.subsonicTicks = s.mach < 0.95 ? s.subsonicTicks + 1 : 0;
                if (s.subsonicTicks >= 10) s.supersonic = false;
            }

            // --- a supersonic craft passing an outside observer: one boom per pass ------------------
            if (!onboard) {
                boolean closer = dist < s.lastDistToPlayer - 0.01;
                if (s.supersonic && s.approaching && !closer && tick - s.lastPassTick > 200
                        && dist < SonicConfig.HEARING_RANGE.get()) {
                    s.lastPassTick = tick;
                    scheduleBoom(SonicSounds.boomForDistance(dist), s.center, dist, 1.2f);
                }
                s.approaching = closer;
            } else {
                s.approaching = false;
            }
            s.lastDistToPlayer = dist;
        }

        // forget structures that are gone
        Iterator<Map.Entry<UUID, ShipState>> it = SHIPS.entrySet().iterator();
        while (it.hasNext()) {
            ShipState s = it.next().getValue();
            if (s.seenTick != tick) {
                s.removed = true;
                it.remove();
            }
        }

        // delayed booms (sound travel time)
        Iterator<PendingBoom> pit = PENDING.iterator();
        while (pit.hasNext()) {
            PendingBoom b = pit.next();
            if (tick >= b.at()) {
                pit.remove();
                double now = eye.distanceTo(b.from());
                SonicSounds.playBoom(b.sound(), b.from(), now, b.volume());
                shake(Math.max(0, 1.0 - now / 256.0) * 0.6);
            }
        }

        if (SonicConfig.DEBUG_HUD.get() && ridingState != null) {
            player.displayClientMessage(Component.literal(String.format("Mach %.2f  (%.1f m/s)",
                    ridingState.mach, ridingState.velocity.length() * 20)), true);
        }
    }

    private static void addShock(ShipState s) {
        Vec3 origin = s.center.add(s.dir.scale(s.halfLen * 0.3));
        double r0 = s.crossR * 1.1;
        double r1 = s.crossR * 7 + 16;
        SonicRenderer.SHOCKS.add(new SonicRenderer.Shock(origin, s.dir, r0, r1, tick, 36f));
        // a second, slower ring a little behind
        SonicRenderer.SHOCKS.add(new SonicRenderer.Shock(origin.subtract(s.dir.scale(s.halfLen * 0.9)), s.dir,
                r0 * 0.7, r1 * 0.65, tick + 3, 44f));
    }

    private static void scheduleBoom(SoundEvent sound, Vec3 from, double dist, float volume) {
        if (dist > SonicConfig.HEARING_RANGE.get()) return;
        long delay = SonicConfig.DELAY_DISTANT_BOOMS.get() ? Math.round(dist / SonicConfig.soundSpeedPerTick()) : 0;
        delay = Math.min(delay, 20 * 20);
        PENDING.add(new PendingBoom(tick + delay, sound, from, volume));
    }

    private static void shake(double amount) {
        if (!SonicConfig.CAMERA_SHAKE.get() || amount <= 0) return;
        double current = shakeAmplitude(0);
        double peak = amount * 2.2 * SonicConfig.SHAKE_STRENGTH.get();
        if (peak > current) {
            shakePeak = peak;
            shakeStart = tick;
        }
    }

    /** Hard jolt first, then a rumble that dies away over {@link #AFTERMATH_TICKS}. */
    private static double shakeAmplitude(float pt) {
        double t = (tick - shakeStart + pt) / AFTERMATH_TICKS;
        if (t < 0 || t >= 1) return 0;
        double jolt = Math.exp(-t * 25);                  // first ~0.5 s
        double rumble = 0.35 * Math.pow(1 - t, 2);        // tail to 8 s
        return shakePeak * Math.max(jolt, rumble);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!SonicConfig.CAMERA_SHAKE.get()) return;
        float pt = (float) event.getPartialTick();
        double amp = shakeAmplitude(pt);
        if (amp < 0.01) return;
        double t = (tick + pt) * 1.9;
        event.setPitch((float) (event.getPitch() + Math.sin(t * 3.1) * amp * 0.6));
        event.setYaw((float) (event.getYaw() + Math.sin(t * 2.3 + 1.7) * amp * 0.5));
        event.setRoll((float) (event.getRoll() + Math.sin(t * 4.7 + 0.4) * amp * 0.4));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        for (ShipState s : SHIPS.values()) s.removed = true;
        SHIPS.clear();
        PENDING.clear();
        SonicRenderer.SHOCKS.clear();
        shakePeak = 0;
        failed = false;
    }
}
