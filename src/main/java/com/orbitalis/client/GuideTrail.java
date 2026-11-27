package com.orbitalis.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;

import net.minecraft.util.Mth;

/**
 * Les traînées de guidage : un ruban de lumière tendu le long d'un chemin, toujours tourné vers la caméra. Un halo large
 * et pâle, un cœur étroit et vif ; des pulsations filent le long du ruban dans le sens de la marche, et des chevrons
 * montrent ce sens. Le ruban garde à peu près la même épaisseur à l'écran, de près comme de loin : il ne devient jamais
 * un fil invisible au bout du chemin. Tout se dessine en quads de couleur (voir {@link FlightCorridor#PIPELINE}).
 */
final class GuideTrail {
    /** Écart entre deux pulsations, et entre deux chevrons, en blocs. */
    private static final float PULSE_PERIOD = 18.0F;

    private GuideTrail() {
    }

    /** Réglages d'un ruban. */
    record Style(int rgb, float width, float angular, float speed, float fadeIn, float fadeOut, float alpha, float chevrons) {
    }

    /**
     * Lisse un chemin en le redécoupant tous les {@code step} blocs environ, le long d'une courbe qui passe par chacun de
     * ses points (Catmull-Rom) : un ruban sans cassures, assez fin pour que les pulsations glissent sans à-coups.
     */
    static List<Vector3f> smooth(List<Vector3f> path, float step) {
        List<Vector3f> out = new ArrayList<>();
        int n = path.size();
        if (n < 2) {
            return new ArrayList<>(path);
        }
        for (int i = 0; i < n - 1; i++) {
            Vector3f p0 = path.get(Math.max(0, i - 1));
            Vector3f p1 = path.get(i);
            Vector3f p2 = path.get(i + 1);
            Vector3f p3 = path.get(Math.min(n - 1, i + 2));
            int pieces = Mth.clamp((int) Math.ceil(p1.distance(p2) / step), 1, 16);
            for (int k = 0; k < pieces; k++) {
                float t = k / (float) pieces;
                float t2 = t * t;
                float t3 = t2 * t;
                out.add(new Vector3f(p1).mul(2.0F)
                        .add(new Vector3f(p2).sub(p0).mul(t))
                        .add(new Vector3f(p0).mul(2.0F).sub(new Vector3f(p1).mul(5.0F)).add(new Vector3f(p2).mul(4.0F)).sub(p3).mul(t2))
                        .add(new Vector3f(p1).mul(3.0F).sub(p0).sub(new Vector3f(p2).mul(3.0F)).add(p3).mul(t3))
                        .mul(0.5F));
            }
        }
        out.add(new Vector3f(path.get(n - 1)));
        return out;
    }

    /**
     * Le ruban, le long d'un chemin exprimé par rapport à la caméra.
     *
     * @param time temps, en secondes : il fait avancer les pulsations et les chevrons
     */
    static void ribbon(BufferBuilder builder, List<Vector3f> path, Style style, float time) {
        int n = path.size();
        if (n < 2) {
            return;
        }
        float[] along = new float[n];
        for (int i = 1; i < n; i++) {
            along[i] = along[i - 1] + path.get(i).distance(path.get(i - 1));
        }
        float total = along[n - 1];
        if (total < 0.01F) {
            return;
        }
        Vector3f[] side = new Vector3f[n];
        Vector3f[] tangent = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            tangent[i] = new Vector3f(path.get(Math.min(n - 1, i + 1))).sub(path.get(Math.max(0, i - 1)));
            if (tangent[i].lengthSquared() < 1.0E-8F) {
                tangent[i].set(0.0F, 1.0F, 0.0F);
            }
            tangent[i].normalize();
            side[i] = facing(tangent[i], path.get(i));
        }
        float flow = time * style.speed();
        // Le halo d'abord, puis le cœur par-dessus.
        for (int layer = 0; layer < 2; layer++) {
            boolean glow = layer == 0;
            for (int i = 0; i < n - 1; i++) {
                int c0 = color(style, along[i], total, flow, glow);
                int c1 = color(style, along[i + 1], total, flow, glow);
                if ((c0 >>> 24) == 0 && (c1 >>> 24) == 0) {
                    continue;
                }
                float w0 = halfWidth(style, path.get(i)) * (glow ? 3.4F : 1.0F);
                float w1 = halfWidth(style, path.get(i + 1)) * (glow ? 3.4F : 1.0F);
                quad(builder, path.get(i), side[i], w0, c0, path.get(i + 1), side[i + 1], w1, c1);
            }
        }
        if (style.chevrons() <= 0.0F) {
            return;
        }
        // Les chevrons avancent avec le ruban : une flèche tous les « chevrons » blocs.
        float offset = flow % style.chevrons();
        if (offset < 0.0F) {
            offset += style.chevrons();
        }
        int i = 0;
        for (float at = offset; at < total; at += style.chevrons()) {
            while (i < n - 2 && along[i + 1] < at) {
                i++;
            }
            float span = Math.max(1.0E-4F, along[i + 1] - along[i]);
            float t = Mth.clamp((at - along[i]) / span, 0.0F, 1.0F);
            Vector3f centre = new Vector3f(path.get(i)).lerp(path.get(i + 1), t);
            Vector3f dir = new Vector3f(tangent[i]).lerp(tangent[i + 1], t).normalize();
            Vector3f across = facing(dir, centre);
            float alpha = envelope(style, at, total) * style.alpha();
            if (alpha <= 0.02F) {
                continue;
            }
            float size = halfWidth(style, centre) * 2.6F;
            int argb = Mth.clamp((int) (alpha * 235.0F), 0, 255) << 24 | mix(style.rgb(), 0xFFFFFF, 0.65F);
            chevron(builder, centre, dir, across, size, size * 0.28F, argb);
        }
    }

    /**
     * Pointillés animés d'un point à un autre (relatifs à la caméra) : ils filent vers {@code to}. Ils montrent par où
     * rejoindre le chemin quand on s'en est écarté.
     */
    static void dashes(BufferBuilder builder, Vector3f from, Vector3f to, int rgb, float width, float angular, float time, float alpha) {
        Vector3f dir = new Vector3f(to).sub(from);
        float length = dir.length();
        if (length < 0.5F) {
            return;
        }
        dir.div(length);
        float dash = Math.max(0.8F, length / 24.0F);
        float offset = (time * dash * 3.0F) % (dash * 2.0F);
        for (float at = offset - dash * 2.0F; at < length; at += dash * 2.0F) {
            float a = Math.max(0.0F, at);
            float b = Math.min(length, at + dash);
            if (b <= a) {
                continue;
            }
            Vector3f p0 = new Vector3f(dir).mul(a).add(from);
            Vector3f p1 = new Vector3f(dir).mul(b).add(from);
            Vector3f across = facing(dir, p0);
            float fade = alpha * Math.min(1.0F, a / (dash * 2.0F) + 0.4F);
            int argb = Mth.clamp((int) (fade * 255.0F), 0, 255) << 24 | rgb;
            float w0 = Math.max(width, angular * p0.length());
            float w1 = Math.max(width, angular * p1.length());
            quad(builder, p0, across, w0, argb, p1, across, w1, argb);
        }
    }

    /**
     * Une cible : quatre équerres autour d'un point, dans le plan perpendiculaire à un axe, et une croix au centre.
     *
     * @param pulse de 0 à 1, gonfle un peu la cible (elle respire)
     */
    static void target(BufferBuilder builder, Vector3f centre, Vector3f axis, float radius, float thickness, int argb, float pulse) {
        Vector3f t = new Vector3f(axis).normalize();
        Vector3f u = new Vector3f(t).cross(Math.abs(t.y) < 0.9F ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(1.0F, 0.0F, 0.0F)).normalize();
        Vector3f v = new Vector3f(t).cross(u).normalize();
        float r = radius * (1.0F + 0.08F * pulse);
        float arm = r * 0.45F;
        for (int corner = 0; corner < 4; corner++) {
            float su = corner == 0 || corner == 3 ? 1.0F : -1.0F;
            float sv = corner < 2 ? 1.0F : -1.0F;
            Vector3f c = new Vector3f(u).mul(su * r).add(new Vector3f(v).mul(sv * r)).add(centre);
            bar(builder, c, new Vector3f(u).mul(-su), arm, thickness, v, argb);
            bar(builder, c, new Vector3f(v).mul(-sv), arm, thickness, u, argb);
        }
        float tick = r * 0.22F;
        bar(builder, new Vector3f(u).mul(-tick).add(centre), u, tick * 2.0F, thickness * 0.8F, v, argb);
        bar(builder, new Vector3f(v).mul(-tick).add(centre), v, tick * 2.0F, thickness * 0.8F, u, argb);
    }

    // ------------------------------------------------------------------

    /** La direction, perpendiculaire au chemin, qui fait face à la caméra (posée à l'origine). */
    private static Vector3f facing(Vector3f tangent, Vector3f at) {
        Vector3f side = new Vector3f(tangent).cross(at);
        if (side.lengthSquared() < 1.0E-8F) {
            side = new Vector3f(tangent).cross(Math.abs(tangent.y) < 0.9F ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(1.0F, 0.0F, 0.0F));
        }
        return side.normalize();
    }

    private static float halfWidth(Style style, Vector3f at) {
        return Math.max(style.width(), style.angular() * at.length());
    }

    /** Présence du ruban à cette distance du départ : il naît en douceur et s'efface au loin. */
    private static float envelope(Style style, float at, float total) {
        float in = style.fadeIn() <= 0.0F ? 1.0F : Mth.clamp(at / style.fadeIn(), 0.0F, 1.0F);
        float outStart = total * style.fadeOut();
        float out = style.fadeOut() >= 1.0F ? 1.0F : 1.0F - Mth.clamp((at - outStart) / Math.max(0.01F, total - outStart), 0.0F, 1.0F);
        return in * in * (3.0F - 2.0F * in) * out * out * (3.0F - 2.0F * out);
    }

    private static int color(Style style, float at, float total, float flow, boolean glow) {
        float presence = envelope(style, at, total) * style.alpha();
        float phase = (at - flow) / PULSE_PERIOD;
        phase -= Mth.floor(phase);
        float bump = Math.max(0.0F, 1.0F - Math.abs(phase - 0.5F) * 5.0F);
        bump = bump * bump;
        float alpha = presence * (glow ? 0.2F + 0.22F * bump : 0.72F + 0.28F * bump);
        int rgb = glow ? style.rgb() : mix(style.rgb(), 0xFFFFFF, 0.3F + 0.55F * bump);
        return Mth.clamp((int) (alpha * 255.0F), 0, 255) << 24 | rgb;
    }

    static int mix(int from, int to, float t) {
        int r = (int) Mth.lerp(t, from >> 16 & 0xFF, to >> 16 & 0xFF);
        int g = (int) Mth.lerp(t, from >> 8 & 0xFF, to >> 8 & 0xFF);
        int b = (int) Mth.lerp(t, from & 0xFF, to & 0xFF);
        return r << 16 | g << 8 | b;
    }

    private static void quad(BufferBuilder builder, Vector3f p0, Vector3f s0, float w0, int c0, Vector3f p1, Vector3f s1, float w1, int c1) {
        builder.addVertex(p0.x - s0.x * w0, p0.y - s0.y * w0, p0.z - s0.z * w0).setColor(c0);
        builder.addVertex(p0.x + s0.x * w0, p0.y + s0.y * w0, p0.z + s0.z * w0).setColor(c0);
        builder.addVertex(p1.x + s1.x * w1, p1.y + s1.y * w1, p1.z + s1.z * w1).setColor(c1);
        builder.addVertex(p1.x - s1.x * w1, p1.y - s1.y * w1, p1.z - s1.z * w1).setColor(c1);
    }

    /** Un chevron pointé dans le sens de la marche, à plat dans le ruban. */
    private static void chevron(BufferBuilder builder, Vector3f centre, Vector3f dir, Vector3f across, float size, float thickness, int argb) {
        Vector3f tip = new Vector3f(dir).mul(size * 0.45F).add(centre);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vector3f end = new Vector3f(dir).mul(-size * 0.45F).add(new Vector3f(across).mul(sign * size * 0.75F)).add(centre);
            Vector3f along = new Vector3f(end).sub(tip);
            float length = along.length();
            if (length < 1.0E-4F) {
                continue;
            }
            Vector3f normal = facing(along.div(length), tip);
            quad(builder, tip, normal, thickness, argb, end, normal, thickness, argb);
        }
    }

    /** Une barre droite de {@code from}, dans la direction {@code dir}, épaisse dans la direction {@code across}. */
    private static void bar(BufferBuilder builder, Vector3f from, Vector3f dir, float length, float thickness, Vector3f across, int argb) {
        Vector3f to = new Vector3f(dir).mul(length).add(from);
        Vector3f half = new Vector3f(across).normalize().mul(thickness * 0.5F);
        builder.addVertex(from.x - half.x, from.y - half.y, from.z - half.z).setColor(argb);
        builder.addVertex(from.x + half.x, from.y + half.y, from.z + half.z).setColor(argb);
        builder.addVertex(to.x + half.x, to.y + half.y, to.z + half.z).setColor(argb);
        builder.addVertex(to.x - half.x, to.y - half.y, to.z - half.z).setColor(argb);
    }
}
