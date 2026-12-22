package dev.yogurt.soundbarrier.client;

import dev.yogurt.soundbarrier.SonicConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Sound ids and playback. Uses ProjecT MACH sounds when present (looked up by id, nothing copied). */
final class SonicSounds {
    private SonicSounds() {}

    private static Boolean mach;

    static boolean hasMach() {
        if (mach == null) mach = ModList.get().isLoaded("projectmach");
        return mach;
    }

    private static SoundEvent ev(String id) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.parse(id));
    }

    /** The boom heard on board / right next to the structure when it crosses Mach 1. */
    static SoundEvent boomClose() {
        return hasMach() ? ev("projectmach:boom_crossing") : ev("minecraft:entity.generic.explode");
    }

    /** The boom an outside observer hears, picked by distance. */
    static SoundEvent boomForDistance(double dist) {
        if (!hasMach()) return ev("minecraft:entity.generic.explode");
        if (dist < 64) return ev("projectmach:boom_pass_near");
        if (dist < 256) return ev("projectmach:boom_pass_mid");
        if (dist < 768) return ev("projectmach:boom_pass_far");
        return ev("projectmach:boom_pass_vfar");
    }

    static SoundEvent windOnce() {
        return hasMach() ? ev("projectmach:wind_stage2") : ev("minecraft:item.elytra.flying");
    }

    /**
     * Plays a boom coming from {@code from}. Minecraft positional sounds fade out after 16 * volume blocks,
     * so distant booms are played from a point a few blocks away in the right direction instead.
     */
    static void playBoom(SoundEvent sound, Vec3 from, double dist, float baseVolume) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !SonicConfig.SOUNDS.get()) return;
        Vec3 ear = mc.player.getEyePosition();
        Vec3 pos = from;
        float falloff = 1f;
        if (dist > 12) {
            Vec3 dir = from.subtract(ear).normalize();
            pos = ear.add(dir.scale(8));
            falloff = (float) Math.max(0.25, 1.0 - dist / SonicConfig.HEARING_RANGE.get());
        }
        float vol = (float) (baseVolume * falloff * SonicConfig.BOOM_VOLUME.get());
        if (vol <= 0.01f) return;
        RandomSource r = RandomSource.create();
        float pitch = 0.9f + r.nextFloat() * 0.2f;
        mc.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.AMBIENT, vol, pitch, r, pos.x, pos.y, pos.z));
    }

    /** Plays the rushing wind once, for {@code ticks} ticks: quick swell, then a long fade. */
    static void playWindOnce(int ticks) {
        if (!SonicConfig.SOUNDS.get()) return;
        Minecraft.getInstance().getSoundManager().play(new OneShotWind(ticks));
    }

    private static final class OneShotWind extends AbstractTickableSoundInstance {
        private final int life;
        private int age;

        OneShotWind(int life) {
            super(windOnce(), SoundSource.AMBIENT, RandomSource.create());
            this.life = life;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.pitch = 1.1f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.x = 0; this.y = 0; this.z = 0;
        }

        @Override
        public void tick() {
            age++;
            if (age >= life) {
                stop();
                return;
            }
            float t = age / (float) life;
            float env = t < 0.06f ? t / 0.06f : (float) Math.pow(1.0 - (t - 0.06f) / 0.94f, 1.6);
            volume = Math.max(0.001f, (float) (env * SonicConfig.LOOP_VOLUME.get()));
            pitch = 1.15f - 0.3f * t;
        }
    }
}
