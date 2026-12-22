package dev.yogurt.soundbarrier.client;

import net.minecraft.world.phys.Vec3;

/** Per-structure tracking data, kept on the client. */
final class ShipState {
    static final int WINDOW = 10;   // ticks of position history used to measure speed
    final java.util.ArrayDeque<Vec3> history = new java.util.ArrayDeque<>();
    Vec3 lastPos;
    Vec3 velocity = Vec3.ZERO;      // blocks per tick, smoothed
    Vec3 center = Vec3.ZERO;        // world centre of the bounding box
    Vec3 prevCenter = Vec3.ZERO;
    Vec3 dir = new Vec3(1, 0, 0);   // smoothed flight direction (for rendering)
    double radius = 1;              // half the bounding box diagonal
    double halfLen = 1;             // half length of the craft along its flight direction
    double crossR = 1;              // radius of its cross-section across the flight direction
    double lx, ly, lz;              // local (unrotated) half extents
    double mach;
    boolean supersonic;
    boolean removed;
    boolean active;                 // big enough to count

    /** Boom can fire again only after the structure slowed back below the transonic start. */
    boolean boomArmed = false;      // armed after 2 s below the transonic start, so craft that appear
                                    // already flying fast (loading in, teleport) do not boom
    int slowTicks;                  // consecutive ticks below the transonic start
    int subsonicTicks;              // consecutive ticks below Mach 0.95 while flagged supersonic
    long lastPassTick = -100000;

    // smoothed effect intensities 0..1, previous tick and current, for interpolation
    float vapor, prevVapor;
    float cone, prevCone;

    // fly-by detection for outside observers
    double lastDistToPlayer = Double.MAX_VALUE;
    boolean approaching;
    long seenTick;
}
