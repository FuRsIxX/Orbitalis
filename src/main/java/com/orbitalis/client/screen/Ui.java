package com.orbitalis.client.screen;

import org.joml.Matrix3x2fStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Le style commun des écrans d'Orbitalis : celui d'une salle de contrôle d'aujourd'hui.
 * <p>
 * Un fond presque noir, des filets fins plutôt que des cadres épais, beaucoup de vide, un texte clair, et la couleur
 * réservée à ce qui a un sens : vert « prêt », ambre « en cours », rouge « non ». Les titres de rubrique sont en
 * petites capitales grises, les valeurs importantes en grand. Tout reste dessiné au pixel, avec la police et les
 * objets du jeu : c'est une salle de contrôle, mais dans Minecraft.
 * <p>
 * Tout y est vivant sans bruit : les panneaux portent une ombre et un reflet, un liseré d'accent ; les boutons
 * s'éclairent en douceur sous la souris, les jauges glissent jusqu'à leur valeur, une pastille d'alerte palpite. Ces
 * mouvements se suivent d'une image à l'autre d'après la place de chaque élément (voir {@link #tween}) : aucun écran
 * n'a rien à retenir pour eux. L'ouverture des écrans est animée à part (voir {@link UiMotion}).
 */
public final class Ui {
    /** Fond des panneaux, et fond un peu plus clair des cartes posées dessus. */
    public static final int BG = 0xF407090C;
    public static final int SURFACE = 0xFF0F1318;
    public static final int SURFACE_HI = 0xFF171C23;
    /** Filets et contours. */
    public static final int LINE = 0xFF232A33;
    public static final int LINE_HI = 0xFF3A4450;
    /** Texte : principal, secondaire, éteint. */
    public static final int TEXT = 0xFFF2F4F7;
    public static final int MUTED = 0xFF8A94A1;
    public static final int DIM = 0xFF4D5661;
    /** L'accent, et les trois couleurs d'état. */
    public static final int ACCENT = 0xFF7CC4FF;
    public static final int OK = 0xFF4ADE80;
    public static final int WARN = 0xFFFFC24A;
    public static final int BAD = 0xFFFF5D5D;

    private Ui() {
    }

    /**
     * Un écran de taille fixe : sa largeur et sa hauteur de dessin. S'il ne tient pas dans la fenêtre à l'échelle
     * d'interface choisie, l'échelle descend d'un cran le temps qu'il est ouvert (voir {@link UiMotion}) : le texte
     * reste net, et la souris tombe juste.
     */
    public interface Sized {
        int designWidth();

        int designHeight();
    }

    // ------------------------------------------------------------------
    // Mouvement
    // ------------------------------------------------------------------

    private static final long START = System.nanoTime();

    /** Temps écoulé, en secondes : il rythme les pulsations. */
    public static float time() {
        return (System.nanoTime() - START) / 1.0E9F;
    }

    /** Une valeur qui suit sa cible d'une image à l'autre : sa valeur affichée, et quand on l'a vue pour la dernière fois. */
    private static final class Tween {
        float value;
        long seen;
    }

    private static final java.util.Map<Long, Tween> TWEENS = new java.util.HashMap<>();
    private static long purgedAt;

    /**
     * Une valeur qui rejoint sa cible en douceur, à la vitesse {@code rate} (par seconde ; 10 : presque arrivée en un
     * tiers de seconde). Elle est reconnue d'une image à l'autre par sa clé (voir {@link #key}) ; restée invisible un
     * moment, elle repart de {@code from}.
     */
    public static float tween(long key, float target, float from, float rate) {
        long now = System.nanoTime();
        if (now - purgedAt > 5_000_000_000L) {
            purgedAt = now;
            TWEENS.values().removeIf(tween -> now - tween.seen > 2_000_000_000L);
        }
        Tween tween = TWEENS.get(key);
        if (tween == null || now - tween.seen > 400_000_000L) {
            if (tween == null) {
                tween = new Tween();
                TWEENS.put(key, tween);
            }
            tween.value = from;
            tween.seen = now;
        }
        float dt = Mth.clamp((now - tween.seen) / 1.0E9F, 0.0F, 0.1F);
        tween.seen = now;
        tween.value += (target - tween.value) * (1.0F - (float) Math.exp(-rate * dt));
        if (Math.abs(target - tween.value) < 0.001F) {
            tween.value = target;
        }
        return tween.value;
    }

    /** La clé d'un élément, d'après sa sorte et sa place à l'écran. */
    public static long key(int kind, int x, int y, int w, int h) {
        return ((long) kind & 0xFF) << 56 | ((long) x & 0x3FFF) << 42 | ((long) y & 0x3FFF) << 28 | ((long) w & 0x3FFF) << 14 | ((long) h & 0x3FFF);
    }

    /** De 0 à 1 en ralentissant à l'arrivée. */
    public static float easeOut(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        float u = 1.0F - t;
        return 1.0F - u * u * u;
    }

    /** Mélange de deux couleurs (opacité comprise). */
    public static int mix(int from, int to, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(t, from >>> 24, to >>> 24);
        int r = (int) Mth.lerp(t, from >> 16 & 0xFF, to >> 16 & 0xFF);
        int g = (int) Mth.lerp(t, from >> 8 & 0xFF, to >> 8 & 0xFF);
        int b = (int) Mth.lerp(t, from & 0xFF, to & 0xFF);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Une pulsation lente, de {@code low} à 1 : pour ce qui demande l'attention sans clignoter. */
    public static float pulse(float low, float speed) {
        return low + (1.0F - low) * (0.5F + 0.5F * Mth.sin(time() * speed));
    }

    public static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /**
     * Un texte ramené à la largeur qu'on lui laisse : entier s'il tient, sinon coupé et terminé par des points de
     * suspension. Aucun texte d'un écran ne doit déborder sur son voisin ; on ne change pas pour autant la taille
     * des caractères, qui reste la même partout.
     */
    public static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String cut = font.plainSubstrByWidth(text, Math.max(0, width - font.width("…")));
        return cut.stripTrailing() + "…";
    }

    /**
     * Un texte mis en lignes, sur un nombre de lignes donné au plus : s'il en faudrait davantage, la dernière se
     * termine par des points de suspension.
     */
    public static java.util.List<String> lines(Font font, Component text, int width, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        java.util.List<net.minecraft.network.chat.FormattedText> split = font.getSplitter().splitLines(text, width, net.minecraft.network.chat.Style.EMPTY);
        for (int i = 0; i < split.size() && i < maxLines; i++) {
            String line = split.get(i).getString();
            if (i == maxLines - 1 && split.size() > maxLines) {
                line = fit(font, line + " " + split.get(i + 1).getString(), width);
            }
            lines.add(line);
        }
        return lines;
    }

    /** La même couleur, plus ou moins transparente. */
    public static int alpha(int color, float alpha) {
        return (Mth.clamp((int) (alpha * 255.0F), 0, 255) << 24) | (color & 0xFFFFFF);
    }

    /** Rectangle aux coins adoucis d'un pixel. */
    public static void round(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x + 1, y, x + w - 1, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Contour fin aux coins adoucis. */
    public static void frame(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x + 1, y, x + w - 1, y + 1, color);
        graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Une ombre douce sous un rectangle : trois contours de plus en plus larges et pâles, un peu plus bas que lui. */
    public static void shadow(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        for (int k = 1; k <= 3; k++) {
            frame(graphics, x - k, y - k + 1, w + 2 * k, h + 2 * k, alpha(0xFF000000, 0.32F / k));
        }
    }

    /**
     * Le panneau d'un écran : fond sombre, ombre portée, un reflet à peine visible en haut, contour fin, et un court
     * liseré d'accent sur son bord supérieur.
     */
    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        shadow(graphics, x, y, w, h);
        round(graphics, x, y, w, h, BG);
        graphics.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 36), 0x10FFFFFF, 0x00FFFFFF);
        frame(graphics, x, y, w, h, LINE);
        graphics.fill(x + 1, y, x + w - 1, y + 1, LINE_HI);
        graphics.fill(x + 10, y, x + 10 + Math.max(8, Math.min(36, w / 8)), y + 1, ACCENT);
    }

    /** Une carte posée sur le panneau : un fond un peu plus clair, qui s'assombrit vers le bas. */
    public static void card(GuiGraphicsExtractor graphics, int x, int y, int w, int h, boolean raised) {
        round(graphics, x, y, w, h, raised ? SURFACE_HI : SURFACE);
        graphics.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 24), raised ? 0x0CFFFFFF : 0x08FFFFFF, 0x00FFFFFF);
        frame(graphics, x, y, w, h, raised ? LINE_HI : LINE);
    }

    /**
     * Une carte de verre pour l'affichage en vol : sombre et translucide, posée sur le monde, avec un filet de couleur
     * sur sa gauche qui dit son état.
     *
     * @param presence de 0 à 1 : la carte apparaît (ou s'efface) avec elle
     */
    public static void glass(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int accent, float presence) {
        if (presence <= 0.01F) {
            return;
        }
        shadow(graphics, x, y, w, h);
        round(graphics, x, y, w, h, alpha(0xFF0A0E13, 0.82F * presence));
        graphics.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 18), alpha(0xFFFFFFFF, 0.07F * presence), 0x00FFFFFF);
        frame(graphics, x, y, w, h, alpha(0xFF3A4450, 0.75F * presence));
        graphics.fill(x, y + 2, x + 2, y + h - 2, alpha(accent, presence));
    }

    public static void hline(GuiGraphicsExtractor graphics, int x, int y, int w) {
        graphics.fill(x, y, x + w, y + 1, LINE);
    }

    /** Titre de rubrique : petites capitales grises. */
    public static void heading(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y) {
        graphics.text(font, text.getString().toUpperCase(java.util.Locale.ROOT), x, y, MUTED, false);
    }

    /** Texte agrandi (les grandes valeurs : l'horloge, l'altitude). */
    public static void big(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, float scale, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        graphics.text(font, text, 0, 0, color, false);
        pose.popMatrix();
    }

    /** Texte aligné à droite. */
    public static void right(GuiGraphicsExtractor graphics, Font font, Component text, int right, int y, int color) {
        graphics.text(font, text, right - font.width(text), y, color, false);
    }

    public static void right(GuiGraphicsExtractor graphics, Font font, String text, int right, int y, int color) {
        graphics.text(font, text, right - font.width(text), y, color, false);
    }

    /** Une ligne « nom ……… valeur ». */
    public static void row(GuiGraphicsExtractor graphics, Font font, Component name, String value, int x, int y, int w, int valueColor) {
        graphics.text(font, fit(font, name.getString(), w - font.width(value) - 6), x, y, MUTED, false);
        right(graphics, font, value, x + w, y, valueColor);
    }

    /** Largeur d'une étiquette d'état. */
    public static int pillWidth(Font font, String text) {
        return font.width(text) + 15;
    }

    /**
     * Étiquette d'état : une pastille de couleur et un mot, dans un contour de la même couleur. La pastille d'une alerte
     * (ambre ou rouge) palpite doucement.
     */
    public static int pill(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
        int w = pillWidth(font, text);
        round(graphics, x, y, w, 11, alpha(color, 0.14F));
        frame(graphics, x, y, w, 11, alpha(color, 0.55F));
        boolean alert = (color & 0xFFFFFF) == (BAD & 0xFFFFFF) || (color & 0xFFFFFF) == (WARN & 0xFFFFFF);
        float beat = alert ? pulse(0.35F, 4.0F) : 1.0F;
        if (alert) {
            graphics.fill(x + 3, y + 3, x + 8, y + 8, alpha(color, 0.3F * beat));
        }
        graphics.fill(x + 4, y + 4, x + 7, y + 7, alpha(color, 0.55F + 0.45F * beat));
        graphics.text(font, text, x + 10, y + 2, color, false);
        return w;
    }

    /** La même, calée à droite. */
    public static void pillRight(GuiGraphicsExtractor graphics, Font font, String text, int right, int y, int color) {
        pill(graphics, font, text, right - pillWidth(font, text), y, color);
    }

    /**
     * Jauge fine. Elle glisse jusqu'à sa valeur (et se remplit à l'ouverture de l'écran) ; sa partie pleine est plus
     * claire en haut, et son bout brille un peu.
     */
    public static void bar(GuiGraphicsExtractor graphics, int x, int y, int w, int h, float share, int color) {
        float shown = tween(key(2, x, y, w, h), Mth.clamp(share, 0.0F, 1.0F), 0.0F, 7.0F);
        if (h >= 3) {
            round(graphics, x, y, w, h, LINE);
        } else {
            graphics.fill(x, y, x + w, y + h, LINE);
        }
        int filled = Math.round(w * shown);
        if (filled <= 0) {
            return;
        }
        graphics.fillGradient(x, y, x + filled, y + h, mix(color, 0xFFFFFFFF, 0.18F), mix(color, 0xFF000000, 0.12F));
        if (h >= 3) {
            graphics.fill(x, y, x + filled, y + 1, alpha(0xFFFFFFFF, 0.22F));
        }
        if (filled < w && filled >= 2) {
            graphics.fill(x + filled - 1, y, x + filled, y + h, mix(color, 0xFFFFFFFF, 0.55F));
        }
    }

    /**
     * Bouton. Plein et clair quand c'est l'action principale, en simple contour sinon ; éteint s'il ne fait rien.
     *
     * @param color couleur de l'action (l'accent, ou le rouge d'un arrêt)
     */
    public static void button(GuiGraphicsExtractor graphics, Font font, Component label, int x, int y, int w, int h, boolean hovered,
            boolean enabled, boolean primary, int color) {
        // Le survol s'allume et s'éteint en douceur.
        float hover = tween(key(1, x, y, w, h), hovered && enabled ? 1.0F : 0.0F, 0.0F, 16.0F);
        if (!enabled) {
            round(graphics, x, y, w, h, SURFACE);
            frame(graphics, x, y, w, h, LINE);
        } else if (primary) {
            if (hover > 0.01F) {
                frame(graphics, x - 1, y - 1, w + 2, h + 2, alpha(color, 0.45F * hover));
            }
            round(graphics, x, y, w, h, mix(color, TEXT, 0.85F * hover));
            graphics.fill(x + 1, y, x + w - 1, y + 1, alpha(0xFFFFFFFF, 0.3F));
            graphics.fill(x + 1, y + h - 1, x + w - 1, y + h, alpha(0xFF000000, 0.22F));
        } else {
            round(graphics, x, y, w, h, SURFACE);
            if (hover > 0.01F) {
                round(graphics, x, y, w, h, alpha(color, 0.22F * hover));
            }
            frame(graphics, x, y, w, h, alpha(color, 0.6F + 0.4F * hover));
            // Sous le survol, un trait de couleur s'étire depuis le milieu du bouton.
            int line = Math.round((w - 6) * hover);
            if (line > 1 && h >= 10) {
                graphics.fill(x + (w - line) / 2, y + h - 2, x + (w + line) / 2, y + h - 1, color);
            }
        }
        String text = fit(font, label.getString().toUpperCase(java.util.Locale.ROOT), w - 4);
        int textColor = !enabled ? DIM : primary ? 0xFF05070A : mix(color, TEXT, hover);
        graphics.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, textColor, false);
    }

    /** Petite pastille ronde (5 pixels). */
    public static void dot(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x + 1, y, x + 4, y + 5, color);
        graphics.fill(x, y + 1, x + 5, y + 4, color);
    }

    public static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
