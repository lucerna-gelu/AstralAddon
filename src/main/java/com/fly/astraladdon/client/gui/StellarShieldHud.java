package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.starlight.StarShield;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class StellarShieldHud {

    private static final ResourceLocation TEXTURE = AstralAddon.key("textures/gui/star_shield.png");
    private static final int SHATTER_TICKS = 15;
    private static final int GUARD_BLOCK_TICKS = 4;
    private static final int GUARD_TICKS = GUARD_BLOCK_TICKS + SHATTER_TICKS;
    // Vanilla blinks for 20 ticks after the health update, which can arrive after the guard effect.
    private static final int GUARD_BLINK_SUPPRESSION_TICKS = 22;
    private static final int MAX_HITS = 4;
    private static final Deque<Hit> HITS = new ArrayDeque<>();
    private static final Deque<Guard> GUARDS = new ArrayDeque<>();

    private static WeakReference<Player> lastPlayer = new WeakReference<>(null);

    public static void shatter(Player player, float before, float after, long seed) {
        updatePlayer(player);
        if (HITS.size() >= MAX_HITS) {
            HITS.removeFirst();
        }
        HITS.addLast(new Hit(before, after, player.level().getGameTime(), seed));
    }

    public static void guard(Player player, float healthWithoutGuard, float prevented, long seed) {
        updatePlayer(player);
        if (GUARDS.size() >= MAX_HITS) {
            GUARDS.removeFirst();
        }
        GUARDS.addLast(new Guard(healthWithoutGuard, healthWithoutGuard + prevented,
                player.level().getGameTime(), seed));
    }

    @Nullable
    public static Frame begin(Player player, float maxHealth) {
        updatePlayer(player);
        long now = player.level().getGameTime();
        HITS.removeIf(hit -> now >= hit.tick() + SHATTER_TICKS);
        GUARDS.removeIf(guard -> now >= guard.tick() + GUARD_BLINK_SUPPRESSION_TICKS);
        float shield = StarShield.amount(player);
        if (shield <= 0F && HITS.isEmpty() && GUARDS.isEmpty()) return null;
        return new Frame(shield, maxHealth, now, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
    }

    public static void renderCompact(GuiGraphics gui, Player player, int heartX, int heartY, boolean hasRowCount) {
        Frame frame = begin(player, player.getMaxHealth());
        if (frame != null) {
            frame.drawCompact(gui, heartX, heartY, hasRowCount);
        }
    }

    public static void clear() {
        lastPlayer = new WeakReference<>(null);
        HITS.clear();
        GUARDS.clear();
    }

    private static void updatePlayer(Player player) {
        if (lastPlayer.get() != player) {
            lastPlayer = new WeakReference<>(player);
            HITS.clear();
            GUARDS.clear();
        }
    }

    public static class Frame {

        private final float shield;
        private final float maxHealth;
        private final long now;
        private final float partial;
        private final List<Heart> hearts = new ArrayList<>();
        private final List<HeartSprite> sprites = new ArrayList<>();
        private float containerTint;

        private Frame(float shield, float maxHealth, long now, float partial) {
            this.shield = shield;
            this.maxHealth = maxHealth;
            this.now = now;
            this.partial = partial;
        }

        public boolean suppressesDamageBlink(int health) {
            Guard guard = GUARDS.peekLast();
            return guard != null && health == Mth.ceil(Math.max(0F, guard.after()));
        }

        public void beginHeart(int index, int x, int y) {
            if (index * 2F >= this.maxHealth) return;
            float protection = Mth.clamp(this.shield - index * 2F, 0F, 2F);
            this.hearts.add(new Heart(index, x, y, protection));
            this.containerTint = protection / 2F;
        }

        public void addSprite(Runnable sprite) {
            this.sprites.add(new HeartSprite(sprite, this.containerTint));
            this.containerTint = 0F;
        }

        public void draw(GuiGraphics gui) {
            gui.flush();
            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            for (Heart heart : this.hearts) {
                if (heart.protection() > 0F) {
                    this.drawGlow(gui, heart);
                }
            }
            for (Heart heart : this.hearts) {
                for (Hit hit : HITS) {
                    float start = Math.max(heart.index() * 2F, hit.after());
                    float end = Math.min(Math.min((heart.index() + 1) * 2F, this.maxHealth), hit.before());
                    if (start >= end) continue;
                    float midpoint = (start + end) / 2F - heart.index() * 2F;
                    this.drawShards(gui, heart.x() + Math.round(midpoint * 4F), heart.y() + 3, heart.index(), hit);
                }
            }
            if (!this.hearts.isEmpty()) {
                this.drawOverflow(gui, this.hearts.getLast());
            }

            for (HeartSprite sprite : this.sprites) {
                float tint = sprite.containerTint();
                gui.setColor(1F + 0.12F * tint, 1F + 0.50F * tint, 1F + 0.86F * tint, 1F);
                sprite.draw().run();
            }
            for (Heart heart : this.hearts) {
                for (Guard guard : GUARDS) {
                    this.drawGuard(gui, heart, guard);
                }
            }
            gui.setColor(1F, 1F, 1F, 1F);
            if (!wasBlend) {
                RenderSystem.disableBlend();
            }
        }

        private void drawCompact(GuiGraphics gui, int heartX, int heartY, boolean hasRowCount) {
            Font font = Minecraft.getInstance().font;
            String label = "+" + Mth.ceil(this.shield);
            int rowCountWidth = hasRowCount ? font.width("x" + Mth.ceil(this.maxHealth / 20F)) : 0;
            int textX = heartX - 6 - rowCountWidth - font.width(label);
            int iconX = textX - 7;
            int iconY = heartY + 4;

            gui.flush();
            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            mote(gui, iconX, iconY, 14, 0.53F, 0.79F, 0.65F);
            mote(gui, iconX, iconY, 7, 0.86F, 0.96F, 1F);
            for (Hit hit : HITS) {
                this.drawShards(gui, iconX, iconY, -1, hit);
            }
            Guard guard = GUARDS.peekLast();
            if (guard != null) {
                this.drawGuardFlash(gui, iconX, iconY, -1, this.now - guard.tick() + this.partial, guard.seed());
            }

            gui.setColor(1F, 1F, 1F, 1F);
            gui.drawString(font, label, textX, heartY + 1, 0xAEDCFF, true);
            gui.flush();
            if (wasBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }

        private void drawGlow(GuiGraphics gui, Heart heart) {
            float protection = heart.protection();
            float pulse = 0.90F + 0.10F * Mth.sin((this.now % 2400L + this.partial) * 0.13F + heart.index() * 0.58F);
            int width = 17 + Math.round(protection * 3F);
            gui.setColor(1F, 1F, 1F, pulse);
            gui.blit(TEXTURE, heart.x() - 8, heart.y() - 10, width, 27,
                    0, 0, 64, 64, 128, 64);

            int count = protection > 1F ? 2 : 1;
            for (int i = 0; i < count; i++) {
                int period = 23 + Math.floorMod(heart.index() * 13 + i * 7, 14);
                float travel = (Math.floorMod(this.now + 19L * heart.index() + 11L * i, period) + this.partial) / period;
                float alpha = Mth.sin(travel * Mth.PI) * (i == 0 ? 0.78F : 0.58F);
                float drift = Mth.sin(travel * Mth.PI + heart.index()) * (i == 0 ? 1.8F : -2.1F);
                int x = heart.x() + Math.round(2F + i * 4F + drift);
                int y = heart.y() - Math.round(travel * (12 + 5 * i));
                mote(gui, x, y, i == 0 ? 5 : 4, 0.77F, 0.91F, alpha);
            }
        }

        private void drawOverflow(GuiGraphics gui, Heart first) {
            float overflow = this.shield - this.maxHealth;
            Font font = Minecraft.getInstance().font;
            if (overflow > 0F) {
                String label = "+" + Mth.ceil(overflow);
                int width = font.width(label);
                int x = first.x() - width - 7;
                gui.setColor(1F, 1F, 1F, 0.78F);
                gui.blit(TEXTURE, x - 5, first.y() - 6, width + 10, 21, 0, 0, 64, 64, 128, 64);
                gui.setColor(1F, 1F, 1F, 1F);
                gui.drawString(font, label, x, first.y() + 1, 0xAEDCFF, true);
                gui.flush();
                RenderSystem.enableBlend();
            }
            for (Hit hit : HITS) {
                if (hit.before() <= Math.max(this.maxHealth, hit.after())) continue;
                int width = font.width("+" + Mth.ceil(hit.before() - this.maxHealth));
                this.drawShards(gui, first.x() - 7 - width / 2, first.y() + 4, -1, hit);
            }
        }

        private void drawShards(GuiGraphics gui, int center, int yCenter, int index, Hit hit) {
            this.drawShards(gui, center, yCenter, index, this.now - hit.tick() + this.partial, hit.seed(), false);
        }

        private void drawShards(GuiGraphics gui, int center, int yCenter, int index, float elapsed, long seed,
                                boolean golden) {
            if (elapsed < 0F || elapsed >= SHATTER_TICKS) return;
            float travel = elapsed / SHATTER_TICKS;
            float fade = 1F - travel;
            mote(gui, center, yCenter, 14, golden ? 1F : 0.94F, golden ? 0.84F : 1F,
                    golden ? 0.53F : 1F, fade * fade);
            float spreadEase = 1F - fade * fade;
            float jitter = Mth.sin((seed & 1023) + index * 0.73F) * 0.30F;
            for (int i = 0; i < 7; i++) {
                float angle = -Mth.PI + jitter + i * (Mth.PI / 6F);
                float spread = spreadEase * (8 + i % 4 * 3);
                int x = center + Math.round(Mth.cos(angle) * spread);
                int y = yCenter + Math.round(Mth.sin(angle) * spread - travel * (golden ? 9F : 4F));
                boolean bright = i % 2 != 0;
                float red;
                float green;
                float blue;
                if (golden) {
                    red = 1F;
                    green = bright ? 0.92F : 0.76F;
                    blue = bright ? 0.70F : 0.39F;
                } else {
                    red = bright ? 0.92F : 0.76F;
                    green = 0.92F;
                    blue = 1F;
                }
                mote(gui, x, y, bright ? 4 : 6, red, green, blue, fade);
            }
        }

        private void drawGuard(GuiGraphics gui, Heart heart, Guard guard) {
            float elapsed = this.now - guard.tick() + this.partial;
            if (elapsed < 0F || elapsed >= GUARD_TICKS) return;
            float base = heart.index() * 2F;
            float start = Math.max(base, guard.withoutGuard());
            float end = Math.min(Math.min(base + 2F, this.maxHealth), guard.after());
            if (end <= start && !(heart.index() == 0 && guard.after() <= 0F)) return;

            int center = heart.x() + Math.round(Mth.clamp((start + end) / 2F - base, 0.5F, 1.5F) * 4F);
            this.drawGuardFlash(gui, center, heart.y() + 3, heart.index(), elapsed, guard.seed());
        }

        private void drawGuardFlash(GuiGraphics gui, int center, int y, int index, float elapsed, long seed) {
            if (elapsed < 0F || elapsed >= GUARD_TICKS) return;
            if (elapsed >= GUARD_BLOCK_TICKS) {
                this.drawShards(gui, center, y, index, elapsed - GUARD_BLOCK_TICKS, seed, true);
                return;
            }

            float block = elapsed / GUARD_BLOCK_TICKS;
            float flare = Mth.sin((0.2F + 0.8F * block) * Mth.PI);
            mote(gui, center, y, 13 + Math.round(4F * flare), 1F, 0.80F, 0.42F, 0.43F + 0.44F * flare);
            mote(gui, center, y - 2, 7, 1F, 0.95F, 0.72F, 0.49F + 0.44F * flare);
        }

        private static void mote(GuiGraphics gui, int x, int y, int size, float red, float green, float alpha) {
            mote(gui, x, y, size, red, green, 1F, alpha);
        }

        private static void mote(GuiGraphics gui, int x, int y, int size, float red, float green, float blue, float alpha) {
            if (alpha <= 0F) return;
            gui.setColor(red, green, blue, alpha);
            gui.blit(TEXTURE, x - size / 2, y - size / 2, size, size, 64, 0, 64, 64, 128, 64);
        }
    }

    private record Heart(int index, int x, int y, float protection) {}

    private record HeartSprite(Runnable draw, float containerTint) {}

    private record Guard(float withoutGuard, float after, long tick, long seed) {}

    private record Hit(float before, float after, long tick, long seed) {}
}
