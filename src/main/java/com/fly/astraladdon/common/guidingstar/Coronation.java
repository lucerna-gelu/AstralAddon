package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Shared timeline and deterministic choreography paths for the Astriform Artifact coronation:
 * <ol>
 *   <li>{@link GuidingStarRitual.Phase#FULFILLING}: Identical merge to Libra; at
 *       {@link GuidingStarRitual#FULFILL_TRANSMUTE_TICK} Fated Star is recalled and the central
 *       starlight pillar erupts; at {@link #FULFILL_END} transitions to {@code CORONATION_WAIT}.</li>
 *   <li>{@link GuidingStarRitual.Phase#CORONATION_WAIT}: Huge central pillar stands in the
 *       courtyard while Fated Star dances around it and the whisper "你的王冠在这里" invites the
 *       player to step inside ({@link #ENTRY_RADIUS}).</li>
 *   <li>{@link GuidingStarRitual.Phase#CORONATION_CEREMONY}: Camera reveals the 12 sky
 *       constellations, summons them one by one to the 12 pillars (pillar burst, crown star tint,
 *       engraved marble 4-face imprint, player-homing particles), then performs the 12-pillar
 *       convergence &amp; crowning supernova finale.</li>
 * </ol>
 */
public final class Coronation {
    public static final String WISH = "guiding_star.astraladdon.wish.astriform";
    public static final String WHISPER_CROWN_HERE = "guiding_star.astraladdon.whisper.crown_here";
    public static final String WHISPER_CROWN_HINT = "guiding_star.astraladdon.whisper.crown_here_hint";
    public static final String WHISPER_SOVEREIGN = "guiding_star.astraladdon.wish.sovereign";

    /** End of the initial Guiding Star + Artifact merge before entering CORONATION_WAIT. */
    public static final int FULFILL_END = GuidingStarRitual.FULFILL_TOTAL_TICKS; // 82 ticks

    /** Horizontal radius around courtyard center where stepping in triggers CORONATION_CEREMONY. */
    public static final double ENTRY_RADIUS = 1.75;

    /** Ceremony timeline (ticks relative to start of CORONATION_CEREMONY). */
    public static final int OPEN = 42;            // Sky constellation reveal
    public static final int BEAT = 38;            // Duration per constellation (1.9s each)
    public static final int SUMMON = 22;          // Sky-to-pillar particle drain & dimming window
    public static final int COUNT = BladeAttunement.values().length; // 12 constellations
    public static final int FINALE = OPEN + COUNT * BEAT;            // 498: all 12 seated -> panoramic infusion & fast orbit
    public static final int CONVERGE = 120;                          // 498..618 (6.0s): massive 12-pillar particle infusion + blade speeds up
    public static final int CLIMAX = FINALE + CONVERGE;              // 618: crowning supernova & sovereign grant!
    public static final int END = CLIMAX + 160;                      // 778 (8.0s): triumphant crown orbit, serene descent & release

    /** Inner-ring chest-plane orbit radius (cleanly inside the 12-pillar ring at r ≈ 9.5..9.9). */
    public static final double INNER_ORBIT_RADIUS = 7.8;
    /** Vertical offset from player feet to chest plane. */
    public static final double CHEST_HEIGHT_OFFSET = 1.15;

    private static final double BASE_ORBIT_OMEGA = 0.072;
    private static final double FAST_ORBIT_OMEGA = 0.32;
    private static final double POST_CLIMAX_OMEGA = 0.25;
    private static final double END_ORBIT_OMEGA = 0.06;

    private Coronation() {}

    /** Graceful ambient inner-ring orbit around the 12 courtyard pillars whenever visiting the Astral Courtyard. */
    public static Vec3 courtyardAmbientOrbitPos(Vec3 center, double gameTime, boolean darkTwin) {
        double angle = gameTime * 0.165 + (darkTwin ? Math.PI : 0.0);
        double y = 2.25 + 0.35 * Math.sin(gameTime * 0.055 + (darkTwin ? Math.PI : 0.0));
        return center.add(Math.cos(angle) * INNER_ORBIT_RADIUS, y, Math.sin(angle) * INNER_ORBIT_RADIUS);
    }

    /** Mirrors any horizontal orbit position 180 degrees around the courtyard center for the twin Dark Sword. */
    public static Vec3 mirrorAroundCenter(Vec3 center, Vec3 pos) {
        return new Vec3(center.x - (pos.x - center.x), pos.y, center.z - (pos.z - center.z));
    }

    /** Graceful dance around the central light pillar during FULFILLING (post-climax) and CORONATION_WAIT. */
    public static Vec3 bladeWaitPos(Vec3 center, double elapsed) {
        double t = Math.max(0.0, elapsed);
        double angle = t * 0.082;
        double radius = 2.65 + 0.55 * Math.sin(t * 0.055);
        double y = 2.15 + 0.85 * Math.sin(t * 0.095) + 0.25 * Math.cos(t * 0.145);
        return center.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

    /**
     * Deterministic Fated Star flight trajectory during {@code CORONATION_CEREMONY}:
     * <ul>
     *   <li>Acts 1 &amp; 2 ({@code 0..FINALE}): gentle dance around the central pillar.</li>
     *   <li>Act 3 ({@code FINALE..CLIMAX}): sweeps outward to the inner ring just inside the 12 pillars
     *       ({@link #INNER_ORBIT_RADIUS}) on the player's chest plane and accelerates into a blazing high-speed orbit.</li>
     *   <li>Act 4 ({@code CLIMAX..END}): sustains fast inner-ring flight during the crowning showcase, then
     *       decelerates and glides gracefully back beside the player as they descend.</li>
     * </ul>
     */
    public static Vec3 bladeCeremonyPos(Vec3 center, double age) {
        double safeAge = Math.max(0.0, age);
        double chestY = playerLift(Math.min(safeAge, END)) + CHEST_HEIGHT_OFFSET;

        if (safeAge < FINALE) {
            double angle = safeAge * BASE_ORBIT_OMEGA;
            double radius = 3.15 + 0.55 * Math.sin(safeAge * 0.048);
            double y = chestY + 0.55 + 0.65 * Math.sin(safeAge * 0.082);
            return center.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
        }

        double baseAngle = FINALE * BASE_ORBIT_OMEGA;
        double startRadius = 3.15 + 0.55 * Math.sin(FINALE * 0.048);
        double startYOffset = 0.55 + 0.65 * Math.sin(FINALE * 0.082);

        if (safeAge < CLIMAX) {
            double u = Mth.clamp((safeAge - FINALE) / (double) CONVERGE, 0.0, 1.0);
            double ringEase = smooth(Math.min(1.0, u / 0.34));
            double radius = Mth.lerp(ringEase, startRadius, INNER_ORBIT_RADIUS);
            double y = chestY + startYOffset * (1.0 - ringEase);
            double angle = baseAngle + integratedAngle(CONVERGE, BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA, u);
            return center.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
        }

        double angleAtClimax = baseAngle + integratedAngle(CONVERGE, BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA, 1.0);
        double postDuration = END - CLIMAX;
        double fastHold = postDuration * 0.64; // first ~5.1s stay blazing fast on the inner ring
        double slowDown = postDuration - fastHold;
        double postAge = Mth.clamp(safeAge - CLIMAX, 0.0, postDuration);

        double angle;
        double radius;
        if (postAge <= fastHold) {
            double u1 = postAge / fastHold;
            angle = angleAtClimax + integratedAngle(fastHold, FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA, u1);
            radius = INNER_ORBIT_RADIUS;
        } else {
            double angleAtHold = angleAtClimax + integratedAngle(fastHold, FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA, 1.0);
            double u2 = (postAge - fastHold) / slowDown;
            angle = angleAtHold + integratedAngle(slowDown, POST_CLIMAX_OMEGA, END_ORBIT_OMEGA, u2);
            radius = Mth.lerp(smooth(u2), INNER_ORBIT_RADIUS, 2.05);
        }
        return center.add(Math.cos(angle) * radius, chestY, Math.sin(angle) * radius);
    }

    /** Exact analytic integral of smoothstep-interpolated angular velocity from {@code w0} to {@code w1} over {@code duration}. */
    private static double integratedAngle(double duration, double w0, double w1, double u) {
        double u3 = u * u * u;
        return duration * (w0 * u + (w1 - w0) * (u3 - 0.5 * u3 * u));
    }

    /** Instantaneous angular speed (rad/tick) of Fated Star during {@code CORONATION_CEREMONY}. */
    public static double bladeAngularSpeed(double age) {
        if (age < FINALE) return BASE_ORBIT_OMEGA;
        if (age < CLIMAX) {
            double u = Mth.clamp((age - FINALE) / (double) CONVERGE, 0.0, 1.0);
            return Mth.lerp(smooth(u), BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA);
        }
        double postDuration = END - CLIMAX;
        double fastHold = postDuration * 0.64;
        double postAge = Mth.clamp(age - CLIMAX, 0.0, postDuration);
        if (postAge <= fastHold) {
            return Mth.lerp(smooth(postAge / fastHold), FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA);
        }
        return Mth.lerp(smooth((postAge - fastHold) / (postDuration - fastHold)), POST_CLIMAX_OMEGA, END_ORBIT_OMEGA);
    }

    /** True while Fated Star is flying its high-speed inner-ring chest-plane orbit (enables snappy sync & strike ribbon). */
    public static boolean bladeFastOrbit(double ceremonyAge) {
        return ceremonyAge >= FINALE && ceremonyAge < END - 28;
    }

    /** Fated Star no longer poses upright above the player; it orbits horizontally on the chest plane. */
    public static boolean bladeUpright(double ceremonyAge) {
        return false;
    }

    /**
     * Player levitation height above courtyard center during {@code CORONATION_CEREMONY}:
     * stays naturally grounded during Acts 1 &amp; 2 (free camera look), then rises gracefully once all 12 pillars light!
     */
    public static double playerLift(double age) {
        if (age < FINALE) {
            return 0.0;
        }
        if (age < CLIMAX) {
            double u = smooth((age - FINALE) / (double) CONVERGE);
            return Mth.lerp(u, 0.0, 1.65) + Math.sin((age - FINALE) * 0.085) * 0.07;
        }
        double u = Mth.clamp((age - CLIMAX) / (double) (END - CLIMAX), 0.0, 1.0);
        if (u < 0.66) {
            return 1.65 + Math.sin((age - CLIMAX) * 0.085) * 0.07;
        }
        double down = smooth((u - 0.66) / 0.34);
        return Mth.lerp(down, 1.65, 0.0);
    }

    /** Number of constellations whose pillars have erupted so far (0..12). */
    public static int seatedCount(double ceremonyAge) {
        if (ceremonyAge < OPEN + SUMMON) return 0;
        if (ceremonyAge >= FINALE) return COUNT;
        int raw = (int) Math.floor((ceremonyAge - OPEN - SUMMON) / (double) BEAT) + 1;
        return Mth.clamp(raw, 0, COUNT);
    }

    private static double smooth(double t) {
        t = Mth.clamp(t, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
