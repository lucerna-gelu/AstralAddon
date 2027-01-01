package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class Coronation {

    public static final ResourceLocation CEREMONY_ID = AstralAddon.key("coronation");
    public static final String WISH = "guiding_star.astraladdon.wish.astriform";
    public static final String WHISPER_CROWN_HERE = "guiding_star.astraladdon.whisper.crown_here";
    public static final String WHISPER_CROWN_HINT = "guiding_star.astraladdon.whisper.crown_here_hint";
    public static final String WHISPER_SOVEREIGN = "guiding_star.astraladdon.wish.sovereign";

    public static final int FULFILL_END = GuidingStarRitual.FULFILL_TOTAL_TICKS;
    public static final double ENTRY_RADIUS = 1.75;

    public static final int OPEN = 42;
    public static final int BEAT = 38;
    public static final int SUMMON = 22;
    public static final int COUNT = BladeAttunement.values().length;
    public static final int FINALE = OPEN + COUNT * BEAT;
    public static final int CONVERGE = 120;
    public static final int CLIMAX = FINALE + CONVERGE;
    public static final int END = CLIMAX + 160;

    /** Inner-ring chest-plane orbit radius inside the 12-pillar ring. */
    public static final double INNER_ORBIT_RADIUS = 7.8;
    public static final double CHEST_HEIGHT_OFFSET = 1.15;

    private static final double BASE_ORBIT_OMEGA = 0.072;
    private static final double FAST_ORBIT_OMEGA = 0.32;
    private static final double POST_CLIMAX_OMEGA = 0.25;
    private static final double END_ORBIT_OMEGA = 0.06;

    public static Vec3 courtyardAmbientOrbitPos(Vec3 center, double gameTime, boolean darkTwin) {
        double phaseOffset = darkTwin ? Math.PI : 0.0;
        double angle = gameTime * 0.165 + phaseOffset;
        double y = 2.25 + 0.35 * Math.sin(gameTime * 0.055 + phaseOffset);
        return center.add(Math.cos(angle) * INNER_ORBIT_RADIUS, y, Math.sin(angle) * INNER_ORBIT_RADIUS);
    }

    public static Vec3 mirrorAroundCenter(Vec3 center, Vec3 pos) {
        return new Vec3(center.x - (pos.x - center.x), pos.y, center.z - (pos.z - center.z));
    }

    public static Vec3 bladeWaitPos(Vec3 center, double elapsed) {
        double t = Math.max(0.0, elapsed);
        double angle = t * 0.082;
        double radius = 2.65 + 0.55 * Math.sin(t * 0.055);
        double y = 2.15 + 0.85 * Math.sin(t * 0.095) + 0.25 * Math.cos(t * 0.145);
        return center.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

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
            double progress = Mth.clamp((safeAge - FINALE) / (double) CONVERGE, 0.0, 1.0);
            double ringEase = smooth(Math.min(1.0, progress / 0.34));
            double radius = Mth.lerp(ringEase, startRadius, INNER_ORBIT_RADIUS);
            double y = chestY + startYOffset * (1.0 - ringEase);
            double angle = baseAngle + integratedAngle(CONVERGE, BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA, progress);
            return center.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
        }

        double angleAtClimax = baseAngle + integratedAngle(CONVERGE, BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA, 1.0);
        double postDuration = END - CLIMAX;
        double fastHold = postDuration * 0.64;
        double slowDown = postDuration - fastHold;
        double postAge = Mth.clamp(safeAge - CLIMAX, 0.0, postDuration);

        double angle;
        double radius;
        if (postAge <= fastHold) {
            double holdProgress = postAge / fastHold;
            angle = angleAtClimax + integratedAngle(fastHold, FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA, holdProgress);
            radius = INNER_ORBIT_RADIUS;
        } else {
            double angleAtHold = angleAtClimax + integratedAngle(fastHold, FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA, 1.0);
            double slowProgress = (postAge - fastHold) / slowDown;
            angle = angleAtHold + integratedAngle(slowDown, POST_CLIMAX_OMEGA, END_ORBIT_OMEGA, slowProgress);
            radius = Mth.lerp(smooth(slowProgress), INNER_ORBIT_RADIUS, 2.05);
        }
        return center.add(Math.cos(angle) * radius, chestY, Math.sin(angle) * radius);
    }

    public static double bladeAngularSpeed(double age) {
        if (age < FINALE) return BASE_ORBIT_OMEGA;
        if (age < CLIMAX) {
            double progress = Mth.clamp((age - FINALE) / (double) CONVERGE, 0.0, 1.0);
            return Mth.lerp(smooth(progress), BASE_ORBIT_OMEGA, FAST_ORBIT_OMEGA);
        }
        double postDuration = END - CLIMAX;
        double fastHold = postDuration * 0.64;
        double postAge = Mth.clamp(age - CLIMAX, 0.0, postDuration);
        if (postAge <= fastHold) {
            return Mth.lerp(smooth(postAge / fastHold), FAST_ORBIT_OMEGA, POST_CLIMAX_OMEGA);
        }
        return Mth.lerp(smooth((postAge - fastHold) / (postDuration - fastHold)), POST_CLIMAX_OMEGA, END_ORBIT_OMEGA);
    }

    public static boolean bladeFastOrbit(double ceremonyAge) {
        return ceremonyAge >= FINALE && ceremonyAge < END - 28;
    }

    public static boolean bladeUpright(double ceremonyAge) {
        return false;
    }

    public static double playerLift(double age) {
        if (age < FINALE) {
            return 0.0;
        }
        if (age < CLIMAX) {
            double progress = smooth((age - FINALE) / (double) CONVERGE);
            return Mth.lerp(progress, 0.0, 1.65) + Math.sin((age - FINALE) * 0.085) * 0.07;
        }
        double progress = Mth.clamp((age - CLIMAX) / (double) (END - CLIMAX), 0.0, 1.0);
        if (progress < 0.66) {
            return 1.65 + Math.sin((age - CLIMAX) * 0.085) * 0.07;
        }
        double down = smooth((progress - 0.66) / 0.34);
        return Mth.lerp(down, 1.65, 0.0);
    }

    public static int seatedCount(double ceremonyAge) {
        if (ceremonyAge < OPEN + SUMMON) return 0;
        if (ceremonyAge >= FINALE) return COUNT;
        int raw = (int) Math.floor((ceremonyAge - OPEN - SUMMON) / (double) BEAT) + 1;
        return Mth.clamp(raw, 0, COUNT);
    }

    private static double integratedAngle(double duration, double startOmega, double endOmega, double progress) {
        double cubed = progress * progress * progress;
        return duration * (startOmega * progress + (endOmega - startOmega) * (cubed - 0.5 * cubed * progress));
    }

    private static double smooth(double t) {
        double clamped = Mth.clamp(t, 0.0, 1.0);
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }
}
