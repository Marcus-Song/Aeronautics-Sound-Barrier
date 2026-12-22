package dev.yogurt.soundbarrier;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SonicConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue SPEED_OF_SOUND;
    public static final ModConfigSpec.DoubleValue TRANSONIC_START;
    public static final ModConfigSpec.DoubleValue MIN_STRUCTURE_SIZE;

    public static final ModConfigSpec.BooleanValue SOUNDS;
    public static final ModConfigSpec.DoubleValue BOOM_VOLUME;
    public static final ModConfigSpec.DoubleValue LOOP_VOLUME;
    public static final ModConfigSpec.BooleanValue DELAY_DISTANT_BOOMS;
    public static final ModConfigSpec.DoubleValue HEARING_RANGE;

    public static final ModConfigSpec.BooleanValue PARTICLES;
    public static final ModConfigSpec.DoubleValue PARTICLE_DENSITY;
    public static final ModConfigSpec.BooleanValue VAPOR_CONE;
    public static final ModConfigSpec.BooleanValue SHOCK_RING;
    public static final ModConfigSpec.DoubleValue EFFECT_SCALE;

    public static final ModConfigSpec.BooleanValue CAMERA_SHAKE;
    public static final ModConfigSpec.DoubleValue SHAKE_STRENGTH;

    public static final ModConfigSpec.BooleanValue DEBUG_HUD;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("When a structure counts as supersonic").push("speed");
        SPEED_OF_SOUND = b.comment("Speed of sound in metres (blocks) per second. Real air is 343; lower it if your craft cannot reach that.",
                        "Mach number = structure speed / this value.")
                .defineInRange("speedOfSound", 100.0, 5.0, 2000.0);
        TRANSONIC_START = b.comment("Mach number where the vapour cone and wind start to build up.")
                .defineInRange("transonicStart", 0.85, 0.3, 0.99);
        MIN_STRUCTURE_SIZE = b.comment("Structures whose largest side is smaller than this many blocks are ignored (debris, single blocks).")
                .defineInRange("minStructureSize", 2.0, 0.0, 64.0);
        b.pop();

        b.comment("Sounds. ProjecT MACH sounds are used when that mod is installed, vanilla sounds otherwise.").push("sound");
        SOUNDS = b.define("enabled", true);
        BOOM_VOLUME = b.defineInRange("boomVolume", 1.0, 0.0, 4.0);
        LOOP_VOLUME = b.comment("Volume of the rushing wind played once (8 s) after breaking the barrier.")
                .defineInRange("loopVolume", 0.8, 0.0, 4.0);
        DELAY_DISTANT_BOOMS = b.comment("Distant observers hear the boom after the sound has travelled to them.")
                .define("delayDistantBooms", true);
        HEARING_RANGE = b.comment("Booms further away than this (blocks) are not played.")
                .defineInRange("hearingRange", 1024.0, 32.0, 8192.0);
        b.pop();

        b.comment("Visual effects (textured meshes, no particles).").push("particles");
        PARTICLES = b.define("enabled", true);
        PARTICLE_DENSITY = b.comment("Opacity multiplier for all effects.")
                .defineInRange("density", 1.0, 0.1, 2.0);
        VAPOR_CONE = b.comment("White condensation cone around the structure near Mach 1.").define("vaporCone", true);
        SHOCK_RING = b.comment("Expanding shock ring and flash when the structure breaks the sound barrier.").define("shockRing", true);
        EFFECT_SCALE = b.comment("Size of the effects relative to the craft (1 = fitted to its length and cross-section).")
                .defineInRange("effectScale", 1.0, 0.3, 3.0);
        b.pop();

        b.push("camera");
        CAMERA_SHAKE = b.define("shake", true);
        SHAKE_STRENGTH = b.defineInRange("shakeStrength", 1.0, 0.0, 4.0);
        b.pop();

        DEBUG_HUD = b.comment("Show the Mach number in the action bar while sitting in a seat of a structure.")
                .define("debugHud", true);

        SPEC = b.build();
    }

    /** Speed of sound in blocks per tick. */
    public static double soundSpeedPerTick() {
        return SPEED_OF_SOUND.get() / 20.0;
    }
}
