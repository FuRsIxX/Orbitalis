package com.orbitalis.client;

import org.joml.Vector3f;

import com.orbitalis.Orbitalis;
import com.orbitalis.phase2.flight.CapsuleEntity;
import com.orbitalis.phase2.survival.SpaceRules;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Le retour sur Terre, sans coupure : le chemin de la montée, à l'envers.
 * <p>
 * Après le freinage, la capsule descend d'abord dans le ciel de l'orbite (voir {@code CapsuleEntity.tickDescent}) : la
 * Terre grandit sous elle, son sol glisse jusqu'à celui du point d'arrivée, le plasma s'allume. Puis elle passe au-dessus
 * de l'Overworld, à la même altitude : le ciel d'en haut (voir {@link SpaceTransition}) reprend la même image, le Soleil et
 * la Lune partent de leur place d'orbite pour rejoindre celle du jeu, et le vrai sol de la région paraît en fondu.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class EarthReturn {
    /** Durées des retours à la normale, en ticks : le Soleil et la Lune, les relevés du sol. */
    private static final float SKY_TICKS = 160.0F;
    private static final float GROUND_TICKS = 60.0F;

    private static long clock;
    private static long notedAt = Long.MIN_VALUE;
    private static boolean notedDescending;
    private static float notedKm;
    private static final Vector3f NOTED_SUN = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Vector3f NOTED_MOON = new Vector3f(0.0F, 1.0F, 0.0F);
    private static float notedYaw;
    private static float notedPitch;

    private static boolean active;
    private static long since;
    /** Tick où le joueur s'est retrouvé à bord, après le passage (-1 tant qu'il ne l'est pas). */
    private static long remountedAt = -1L;
    private static final Vector3f FROM_SUN = new Vector3f();
    private static final Vector3f FROM_MOON = new Vector3f();
    private static ResourceKey<Level> lastDimension;

    private EarthReturn() {
    }

    /** La capsule du joueur, si elle descend de l'orbite. */
    static CapsuleEntity descending() {
        CapsuleEntity cabin = PilotControls.cabin();
        return cabin != null && cabin.descending() ? cabin : null;
    }

    /** Part de la descente faite, de 0 (en orbite) à 1 (au passage au-dessus de la Terre). */
    static float progress(CapsuleEntity cabin) {
        float arrival = 52.0F;
        float t = Mth.clamp((CapsuleEntity.ORBIT_KM - cabin.flightKm()) / (CapsuleEntity.ORBIT_KM - arrival), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Ce que montre le ciel de l'orbite pendant la descente : de quoi le reprendre de l'autre côté. */
    static void note(Vector3f sun, Vector3f moon) {
        CapsuleEntity cabin = descending();
        notedDescending = cabin != null;
        if (cabin == null) {
            return;
        }
        notedAt = clock;
        notedKm = cabin.flightKm();
        NOTED_SUN.set(sun);
        NOTED_MOON.set(moon);
        if (Minecraft.getInstance().player != null) {
            notedYaw = Minecraft.getInstance().player.getYRot();
            notedPitch = Minecraft.getInstance().player.getXRot();
        }
    }

    /** Vrai si la capsule de ce joueur s'apprête à passer au-dessus de la Terre. */
    static boolean expecting() {
        return notedDescending && notedKm < 90.0F && clock - notedAt < 40;
    }

    /** Vrai pendant le passage : l'écran du changement de monde reste transparent. */
    static boolean hidingLoad() {
        return expecting() || active && clock - since < 100;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        clock++;
        Minecraft minecraft = Minecraft.getInstance();
        ResourceKey<Level> dimension = minecraft.level == null ? null : minecraft.level.dimension();
        if (dimension != lastDimension) {
            boolean arriving = dimension == Level.OVERWORLD && lastDimension == SpaceRules.ORBIT && expecting();
            if (dimension == Level.OVERWORLD && lastDimension == SpaceRules.ORBIT) {
                Orbitalis.LOGGER.info("Retour sur Terre {} (descente {}, {} km, il y a {} ticks)", arriving ? "sans coupure" : "ordinaire",
                        notedDescending, Math.round(notedKm), clock - notedAt);
            }
            active = arriving;
            if (arriving) {
                since = clock;
                remountedAt = -1L;
                FROM_SUN.set(NOTED_SUN);
                FROM_MOON.set(NOTED_MOON);
            }
            lastDimension = dimension;
        }
        if (active && remountedAt < 0 && minecraft.player != null && minecraft.player.getVehicle() instanceof CapsuleEntity) {
            remountedAt = clock;
        }
        if (active && clock - since < 6 && minecraft.player != null) {
            minecraft.player.setYRot(notedYaw);
            minecraft.player.setXRot(notedPitch);
            minecraft.player.yRotO = notedYaw;
            minecraft.player.xRotO = notedPitch;
        }
        if (active && clock - since > SKY_TICKS + 200) {
            active = false;
        }
    }

    /**
     * Au passage, le joueur retrouve sa capsule au bout de quelques ticks : en attendant, le plasma de la rentrée emplit
     * la vue (on ne voit pas la cabine disparaître), puis s'estompe une fois à bord.
     */
    @SubscribeEvent
    static void onGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Post event) {
        if (!active || clock - since > 80) {
            return;
        }
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float glare = remountedAt < 0 ? 1.0F : 1.0F - Mth.clamp((clock - remountedAt + partial) / 12.0F, 0.0F, 1.0F);
        if (glare <= 0.0F) {
            return;
        }
        var graphics = event.getGuiGraphics();
        int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        graphics.fill(0, 0, width, height, (int) (glare * 235) << 24 | 0xFF9A52);
        graphics.fill(0, height / 4, width, height * 3 / 4, (int) (glare * 120) << 24 | 0xFFE2B8);
    }

    private static float elapsed() {
        return clock - since + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static Vector3f blend(Vector3f from, Vector3f to, float t) {
        Vector3f mixed = new Vector3f(from).normalize().lerp(new Vector3f(to).normalize(), t);
        return mixed.lengthSquared() < 1.0E-6F ? new Vector3f(to) : mixed.normalize();
    }

    /** Le Soleil au-dessus de la Terre : là où on le voyait en orbite, puis à sa place dans le ciel du jeu. */
    static Vector3f sun(Vector3f world) {
        return active ? blend(FROM_SUN, world, ease(elapsed() / SKY_TICKS)) : world;
    }

    /** La Lune, de même. */
    static Vector3f moon(Vector3f world) {
        return active ? blend(FROM_MOON, world, ease(elapsed() / SKY_TICKS)) : world;
    }

    /** Opacité des relevés du vrai sol juste après le passage : ils paraissent en fondu. */
    static float groundFade() {
        return active ? ease(elapsed() / GROUND_TICKS) : 1.0F;
    }

    /**
     * Le sol de l'orbite pendant la descente : de sa place d'orbite ({@code orbit}), il glisse jusqu'à celui du point
     * d'arrivée ({@code arrival}), à une répétition près de l'image de la planète (on voit donc le même sol des deux
     * côtés du passage).
     */
    static float glide(float orbit, float arrival, float progress) {
        float nearest = arrival + SkyBodies.TILE * Math.round((orbit - arrival) / SkyBodies.TILE);
        return Mth.lerp(progress, orbit, nearest);
    }
}
