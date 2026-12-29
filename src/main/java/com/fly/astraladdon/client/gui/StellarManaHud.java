package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.WhereStarsReturnEffects;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect.Style;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class StellarManaHud {
    private static final ResourceLocation STAR = AstralAddon.key("textures/gui/mana_star_frames.png");
    private static final int FIELD_WIDTH = 116;
    private static final int FIELD_HEIGHT = 48;
    private static final int MAX_HUD_GLIMMER = 120;
    private static final int FRAMES_PER_ROW = 5;
    private static final int FULL_FRAME = FRAMES_PER_ROW * FRAMES_PER_ROW - 1;
    private static final int FRAME_SIZE = 32;
    private static final int ATLAS_SIZE = FRAMES_PER_ROW * FRAME_SIZE;
    private static final int STAR_SIZE = 15;

    private static final List<StarSite> PRIMARY_SITES = makePrimarySites();
    private static final List<GlimmerDot> GLIMMER_DOTS = makeGlimmerDots();
    private static final float[] CHARGES = new float[StellarMana.MAX_DISPLAY_STARS];

    private static CachedGlimmerOrder cachedGlimmerOrder;
    private static WeakReference<LocalPlayer> flashPlayer = new WeakReference<>(null);
    private static double lastMana = -1;
    private static int lastCapacity;
    private static double lastStars = -1;
    private static int lastStarCapacity;
    private static String manaText;

    private StellarManaHud() {}

    public static void clear() {
        flashPlayer = new WeakReference<>(null);
        cachedGlimmerOrder = null;
        lastMana = -1;
        lastStars = -1;
        manaText = null;
        StellarManaHudEffects.clear();
    }

    public static void flashSpend(StellarManaSpendEffect spend, RandomSource random) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        usePlayer(player);
        Style style = spend.style();

        if (style.isStarPool()) {
            boolean restoring = style == Style.STAR_REKINDLE;
            if (restoring) WhereStarsReturnEffects.onLocalManaRestored(true);
            var state = new StellarMana(0, StellarMana.INITIAL_CAPACITY, spend.after(), spend.capacity(),
                    false, 0, 0, spend.orderSeed(), 0, false);
            int starCount = state.displayedStars();
            boolean triggered = false;
            for (int site = 0; site < starCount; site++) {
                int rank = StellarManaSky.hudStarRank(state, site);
                float delta = restoring
                        ? Math.max(0F, state.starCharge(spend.after(), rank) - state.starCharge(spend.before(), rank))
                        : state.starLoss(spend.before(), spend.after(), rank);
                if (delta > 0) {
                    StellarManaHudEffects.triggerStar(site, style, player.tickCount, spend.capacity(),
                            Mth.clamp(Mth.sqrt(delta), 0.55F, 1F), random);
                    triggered = true;
                }
            }
            if (!triggered && starCount > 0) {
                StellarManaHudEffects.triggerStar(starCount - 1, style, player.tickCount, spend.capacity(), 0.85F, random);
            }
            return;
        }

        boolean restoringGlimmer = style == Style.GLIMMER_RETURN;
        if (restoringGlimmer) WhereStarsReturnEffects.onLocalManaRestored(false);
        double delta = restoringGlimmer
                ? Math.max(0, spend.after() - spend.before())
                : Math.max(0, spend.before() - spend.after());
        if (delta <= 0) return;
        int visualCount = hudGlimmerCount(spend.capacity());
        var order = glimmerOrder(visualCount, spend.orderSeed());
        double lowLit = Mth.clamp(Math.min(spend.before(), spend.after()) * visualCount / spend.capacity(), 0.0, visualCount);
        double highLit = Mth.clamp(Math.max(spend.before(), spend.after()) * visualCount / spend.capacity(), 0.0, visualCount);

        int highest = Math.min(visualCount - 1, Mth.ceil(highLit) - 1);
        int lowest = Math.max(0, Mth.floor(lowLit));
        var anchors = new ArrayList<GlimmerDot>();
        int maxAnchors = switch (style) {
            case STREAM_SIPHON, QUIET_FADE -> 3;
            case STAR_DRIZZLE, GLIMMER_RETURN, PURIFY_BLOOM -> 4;
            case SHIELD_WEAVE -> 5;
            default -> 6;
        };

        if (highest >= lowest) {
            int span = highest - lowest + 1;
            int step = Math.max(1, span / maxAnchors);
            for (int rank = highest; rank >= lowest && anchors.size() < maxAnchors; rank -= step) {
                anchors.add(order.dotByRank()[rank]);
            }
        }
        if (anchors.isEmpty() && visualCount > 0) {
            int fallbackRank = Mth.clamp(Mth.floor(restoringGlimmer ? highLit : lowLit), 0, visualCount - 1);
            anchors.add(order.dotByRank()[fallbackRank]);
        }

        float strength = Mth.clamp((float) Math.sqrt(delta / 14.0), 0.42F, 1F);
        StellarManaHudEffects.triggerGlimmer(style, player.tickCount, strength, random.nextInt(), anchors);
    }

    private static void usePlayer(LocalPlayer player) {
        if (player != flashPlayer.get()) {
            flashPlayer = new WeakReference<>(player);
            StellarManaHudEffects.clear();
        }
    }

    public static void render(GuiGraphics gui, DeltaTracker time) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.options.hideGui || client.player.isSpectator()
                || !StellarMana.isUnlocked(client.player)) return;
        var state = client.player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        if (state == null) return;
        usePlayer(client.player);

        int x = 7;
        int bottom = gui.guiHeight() - 7;
        if (gui.guiWidth() / 2 - 94 < x + FIELD_WIDTH) bottom -= 47;
        int numbersHeight = state.showNumbers() ? 11 : 0;
        int y = bottom - numbersHeight - FIELD_HEIGHT;

        int now = client.player.tickCount;
        float partial = time.getGameTimeDeltaPartialTick(true);

        var shieldPulse = StellarManaHudEffects.pruneAndSampleShieldPulse(now, partial);
        int fieldX = x + shieldPulse.shakeX();
        int fieldY = y + shieldPulse.shakeY();

        // 1. Independent miniature starry background (glimmer / 星屑).
        int visualGlimmer = hudGlimmerCount(state.capacity());
        var order = glimmerOrder(visualGlimmer, state.glimmerOrderSeed());
        double displayedMana = StellarManaSky.hudDisplayedMana(state, partial);
        double litGlimmer = state.scaledGlimmerStars(displayedMana, visualGlimmer);
        drawGlimmerField(gui, fieldX, fieldY, order, litGlimmer, shieldPulse.flash(), now, partial);

        // 2. Glimmer consumption effects & untextured star-burst dust/rings/rays.
        StellarManaHudEffects.renderGlimmerEffects(gui, fieldX, fieldY, now, partial);
        int starCount = state.displayedStars();
        for (int site = 0; site < starCount; site++) {
            CHARGES[site] = StellarManaSky.hudStarCharge(state, site, partial);
            var pos = PRIMARY_SITES.get(site);
            StellarManaHudEffects.renderStarBurstPixels(gui, site, fieldX + pos.x(), fieldY + pos.y(),
                    state.starCapacity(), now, partial);
        }

        // 3. Independent bright stars (曜星) & textured gateway-star flares.
        gui.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int site = 0; site < starCount; site++) {
            var pos = PRIMARY_SITES.get(site);
            int sx = fieldX + pos.x();
            int sy = fieldY + pos.y();
            drawStar(gui, sx, sy, CHARGES[site]);
            StellarManaHudEffects.renderStarBurstFlare(gui, site, sx, sy, now, partial);
        }
        RenderSystem.disableBlend();

        // 4. Optional dual-pool numeric readout.
        if (ModConfigAA.showManaNumbers() && state.showNumbers()) {
            if (state.mana() != lastMana || state.capacity() != lastCapacity
                    || state.stars() != lastStars || state.starCapacity() != lastStarCapacity) {
                lastMana = state.mana();
                lastCapacity = state.capacity();
                lastStars = state.stars();
                lastStarCapacity = state.starCapacity();
                manaText = Component.translatable("hud.astraladdon.mana.numbers",
                        formatValue(lastStars), lastStarCapacity,
                        formatValue(lastMana), lastCapacity).getString();
            }
            gui.drawString(client.font, manaText, x + 2, bottom - 8, 0xDFE8FF, true);
        }
    }

    static int hudGlimmerCount(int capacity) {
        return Mth.clamp(Math.round(capacity * (float) MAX_HUD_GLIMMER / StellarMana.PROGRESSION_LIMIT), 1, MAX_HUD_GLIMMER);
    }

    private static String formatValue(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05
                ? Long.toString(Math.round(value))
                : String.format(Locale.ROOT, "%.1f", value);
    }

    private static void drawGlimmerField(GuiGraphics gui, int originX, int originY, CachedGlimmerOrder order,
                                         double litGlimmer, float goldFlash, int now, float partial) {
        if (litGlimmer <= 0) return;
        var dots = order.dotByRank();
        int maxRank = Math.min(dots.length, Mth.ceil(litGlimmer));
        boolean flashingGold = goldFlash > 0.01F;
        for (int rank = 0; rank < maxRank; rank++) {
            float charge = (float) Mth.clamp(litGlimmer - rank, 0.0, 1.0);
            if (charge <= 0F) continue;
            float smooth = charge * charge * (3F - 2F * charge);
            var dot = dots[rank];
            float phase = (Math.floorMod(now + dot.offset(), dot.period()) + partial) / dot.period();
            float crest = 0.5F + 0.5F * Mth.cos(phase * Mth.TWO_PI);
            float wink = 0.62F + 0.58F * crest * crest * crest;
            int baseAlpha = Math.min(255, (int) (dot.opacity() * smooth * wink));
            int alpha = flashingGold
                    ? Math.min(255, Math.round(Mth.lerp(goldFlash, baseAlpha, 255F * smooth)))
                    : baseAlpha;
            if (alpha <= 0) continue;
            int rgb = dot.color();
            if (flashingGold) {
                int targetGold = dot.accent() ? 0xFFF8CF : (goldFlash > 0.55F ? 0xFFED96 : 0xFFD65E);
                rgb = lerpRgb(rgb, targetGold, Mth.clamp(goldFlash * 1.25F, 0F, 1F));
            }
            int px = originX + dot.x();
            int py = originY + dot.y();
            pixel(gui, px, py, alpha << 24 | rgb);
            if (flashingGold && goldFlash > 0.30F && (dot.accent() || rank % 3 == 0)) {
                int glintAlpha = (int) (alpha * goldFlash * 0.42F);
                if (glintAlpha > 4) {
                    int glint = glintAlpha << 24 | 0xFFE382;
                    pixel(gui, px - 1, py, glint);
                    pixel(gui, px + 1, py, glint);
                    pixel(gui, px, py - 1, glint);
                    pixel(gui, px, py + 1, glint);
                }
            } else if (dot.accent() && alpha > 110) {
                int haloAlpha = (int) (alpha * 0.28F);
                int halo = haloAlpha << 24 | 0xD6E8FF;
                pixel(gui, px - 1, py, halo);
                pixel(gui, px + 1, py, halo);
                pixel(gui, px, py - 1, halo);
                pixel(gui, px, py + 1, halo);
            }
        }
    }

    private static int lerpRgb(int from, int to, float t) {
        int r = Math.round(Mth.lerp(t, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
        int g = Math.round(Mth.lerp(t, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
        int b = Math.round(Mth.lerp(t, from & 0xFF, to & 0xFF));
        return (r << 16) | (g << 8) | b;
    }

    private static void drawStar(GuiGraphics gui, int x, int y, float charge) {
        int frame = Math.round(charge * FULL_FRAME);
        if (frame == 0) return;
        int u = frame % FRAMES_PER_ROW * FRAME_SIZE;
        int v = frame / FRAMES_PER_ROW * FRAME_SIZE;
        gui.blit(STAR, x - STAR_SIZE / 2, y - STAR_SIZE / 2, STAR_SIZE, STAR_SIZE,
                u, v, FRAME_SIZE, FRAME_SIZE, ATLAS_SIZE, ATLAS_SIZE);
    }

    private static void pixel(GuiGraphics gui, int x, int y, int color) {
        gui.fill(x, y, x + 1, y + 1, color);
    }

    private static CachedGlimmerOrder glimmerOrder(int count, long seed) {
        if (cachedGlimmerOrder != null && cachedGlimmerOrder.count() == count && cachedGlimmerOrder.seed() == seed) {
            return cachedGlimmerOrder;
        }
        int[] indices = new int[count];
        for (int i = 0; i < count; i++) {
            indices[i] = i;
        }
        if (seed != 0 && count > 1) {
            var random = RandomSource.create(seed);
            for (int i = count - 1; i > 0; i--) {
                int swap = random.nextInt(i + 1);
                int tmp = indices[i];
                indices[i] = indices[swap];
                indices[swap] = tmp;
            }
        }
        var dotByRank = new GlimmerDot[count];
        for (int rank = 0; rank < count; rank++) {
            dotByRank[rank] = GLIMMER_DOTS.get(indices[rank]);
        }
        cachedGlimmerOrder = new CachedGlimmerOrder(count, seed, dotByRank);
        return cachedGlimmerOrder;
    }

    private static List<StarSite> makePrimarySites() {
        var random = RandomSource.create(423290L);
        var candidates = new ArrayList<StarSite>(64);
        int marginX = 11;
        int marginY = 10;
        int spanX = FIELD_WIDTH - marginX * 2;
        int spanY = FIELD_HEIGHT - marginY * 2;
        for (int i = 0; i < 64; i++) {
            int px = marginX + random.nextInt(spanX + 1);
            int py = marginY + random.nextInt(spanY + 1);
            candidates.add(new StarSite(px, py));
        }

        var selected = new ArrayList<StarSite>(StellarMana.MAX_DISPLAY_STARS);
        selected.add(candidates.removeFirst());
        while (selected.size() < StellarMana.MAX_DISPLAY_STARS) {
            int bestIndex = 0;
            double bestMinDist = -1;
            for (int i = 0; i < candidates.size(); i++) {
                var c = candidates.get(i);
                double nearest = Double.POSITIVE_INFINITY;
                for (var placed : selected) {
                    double dx = c.x() - placed.x();
                    double dy = (c.y() - placed.y()) * 1.15;
                    nearest = Math.min(nearest, dx * dx + dy * dy);
                }
                if (nearest > bestMinDist) {
                    bestMinDist = nearest;
                    bestIndex = i;
                }
            }
            selected.add(candidates.remove(bestIndex));
        }
        return List.copyOf(selected);
    }

    private static List<GlimmerDot> makeGlimmerDots() {
        var random = RandomSource.create(820381L);
        var dots = new ArrayList<GlimmerDot>(MAX_HUD_GLIMMER);
        boolean[][] occupied = new boolean[FIELD_WIDTH][FIELD_HEIGHT];
        double cx = (FIELD_WIDTH - 1) * 0.5;
        double cy = (FIELD_HEIGHT - 1) * 0.5;
        double rx = FIELD_WIDTH * 0.48;
        double ry = FIELD_HEIGHT * 0.47;

        int attempts = 0;
        while (dots.size() < MAX_HUD_GLIMMER && attempts < 4000) {
            attempts++;
            int px = 2 + random.nextInt(FIELD_WIDTH - 4);
            int py = 2 + random.nextInt(FIELD_HEIGHT - 4);
            double nx = Math.abs((px - cx) / rx);
            double ny = Math.abs((py - cy) / ry);
            if (Math.pow(nx, 2.5) + Math.pow(ny, 2.5) > 1.0) continue;
            if (occupied[px][py]) continue;
            if (attempts < 2500 && hasNeighbor(occupied, px, py)) continue;

            occupied[px][py] = true;
            int opacity = 95 + random.nextInt(125);
            int roll = random.nextInt(10);
            int color = roll < 2 ? 0xE6F2FF : (roll < 5 ? 0xCCBAF2 : 0xA8C8F8);
            boolean accent = roll == 0;
            int period = 30 + random.nextInt(54);
            int offset = random.nextInt(period);
            dots.add(new GlimmerDot(px, py, opacity, color, accent, period, offset));
        }
        return List.copyOf(dots);
    }

    private static boolean hasNeighbor(boolean[][] occupied, int x, int y) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx >= 0 && nx < FIELD_WIDTH && ny >= 0 && ny < FIELD_HEIGHT && occupied[nx][ny]) {
                    return true;
                }
            }
        }
        return false;
    }

    private record StarSite(int x, int y) {}

    record GlimmerDot(int x, int y, int opacity, int color, boolean accent, int period, int offset) {}

    private record CachedGlimmerOrder(int count, long seed, GlimmerDot[] dotByRank) {}
}
