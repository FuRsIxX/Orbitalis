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
 * L'arrivée en orbite au bout d'une montée, sans coupure.
 * <p>
 * Au-dessus de l'Overworld, le ciel de l'espace paraît peu à peu (voir {@link SpaceTransition}) : à la hauteur où la
 * capsule change de monde, on voit déjà les étoiles, le Soleil, la Lune et la Terre d'en haut. De l'autre côté, le ciel
 * de l'orbite reprend exactement cette image : la Terre vue de la même hauteur, le même sol à la même place, le Soleil
 * et la Lune là où ils étaient. Puis, en quelques secondes, chacun rejoint sa place d'orbite : la Terre s'éloigne un peu,
 * le sol se met à défiler, le Soleil se lève. L'écran de chargement, lui, reste transparent (voir {@link WarpLoadingScreen}).
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class OrbitArrival {
    /** Hauteur de caméra au-dessus de laquelle un changement de monde vers l'orbite est attendu, en blocs. */
    private static final double EXPECT_FROM = 700.0;
    /** Durées des retours à la normale, en ticks : la hauteur, la mise en défilement du sol, le Soleil et la Lune. */
    private static final float ALTITUDE_TICKS = 160.0F;
    private static final float RAMP_TICKS = 200.0F;
    private static final float SKY_TICKS = 600.0F;

    /** Horloge du client, en ticks. */
    private static long clock;
    /** Ce qu'on voyait au-dessus de l'Overworld à la dernière image, et quand. */
    private static long notedAt = Long.MIN_VALUE;
    private static boolean notedAscending;
    private static double notedHeight;
    private static float notedAltitude;
    private static float notedX;
    private static float notedZ;
    private static final Vector3f NOTED_SUN = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Vector3f NOTED_MOON = new Vector3f(0.0F, 1.0F, 0.0F);
    private static PlanetSurface.Site notedSite;
    /** Ce qui venait de se séparer de la capsule, et depuis quand : on le voit encore s'éloigner, de l'autre côté. */
    private static com.orbitalis.phase1.spaceport.RocketShape notedSeparated;
    private static int notedSeparatedFrom;
    private static float notedSeparationAge;
    private static com.orbitalis.phase1.spaceport.RocketShape separated;
    private static int separatedFrom;
    private static float separationAge;
    /** Où regardait le joueur : il continue de regarder là, de l'autre côté. */
    private static float notedYaw;
    private static float notedPitch;

    /** L'arrivée en cours, s'il y en a une. */
    private static boolean active;
    private static long since;
    private static float fromAltitude;
    private static float fromX;
    private static float fromZ;
    private static final Vector3f FROM_SUN = new Vector3f();
    private static final Vector3f FROM_MOON = new Vector3f();
    private static PlanetSurface.Site site;
    private static ResourceKey<Level> lastDimension;

    private OrbitArrival() {
    }

    /** Ce que montre le ciel au-dessus de l'Overworld, à cette image : de quoi le reprendre tel quel de l'autre côté. */
    static void note(double height, float altitude, float x, float z, Vector3f sun, Vector3f moon, PlanetSurface.Site surface) {
        notedAt = clock;
        notedHeight = height;
        notedAltitude = altitude;
        notedX = x;
        notedZ = z;
        NOTED_SUN.set(sun);
        NOTED_MOON.set(moon);
        notedSite = surface;
        if (Minecraft.getInstance().player != null) {
            notedYaw = Minecraft.getInstance().player.getYRot();
            notedPitch = Minecraft.getInstance().player.getXRot();
        }
        CapsuleEntity cabin = PilotControls.cabin();
        notedAscending = cabin != null && cabin.getPhase() == CapsuleEntity.Phase.ASCENT;
        notedSeparated = cabin == null ? null : cabin.separatedShape();
        notedSeparatedFrom = cabin == null ? 0 : cabin.separatedFrom();
        notedSeparationAge = cabin == null ? -1.0F : cabin.separationAge(0.0F);
    }

    /** Vrai si la capsule de ce joueur s'apprête à passer en orbite : l'écran du changement de monde doit rester invisible. */
    static boolean expecting() {
        return notedAscending && notedHeight >= EXPECT_FROM && clock - notedAt < 40;
    }

    /** Vrai pendant une arrivée, et juste avant : l'écran de chargement ne se dessine pas. */
    static boolean hidingLoad() {
        return expecting() || active && clock - since < 100;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        clock++;
        Minecraft minecraft = Minecraft.getInstance();
        ResourceKey<Level> dimension = minecraft.level == null ? null : minecraft.level.dimension();
        if (dimension != lastDimension) {
            boolean arriving = dimension == SpaceRules.ORBIT && lastDimension == Level.OVERWORLD && expecting();
            if (dimension == SpaceRules.ORBIT && lastDimension == Level.OVERWORLD) {
                Orbitalis.LOGGER.info("Arrivée en orbite {} (montée {}, hauteur {}, il y a {} ticks)", arriving ? "sans coupure" : "ordinaire",
                        notedAscending, Math.round(notedHeight), clock - notedAt);
            }
            active = arriving;
            if (arriving) {
                since = clock;
                fromAltitude = notedAltitude;
                fromX = notedX;
                fromZ = notedZ;
                FROM_SUN.set(NOTED_SUN);
                FROM_MOON.set(NOTED_MOON);
                site = notedSite;
                separated = notedSeparated;
                separatedFrom = notedSeparatedFrom;
                separationAge = notedSeparationAge;
            }
            lastDimension = dimension;
        }
        // Le regard du joueur ne saute pas au passage : le jeu le remet droit en changeant de monde, on le lui rend.
        if (active && clock - since < 6 && minecraft.player != null) {
            minecraft.player.setYRot(notedYaw);
            minecraft.player.setXRot(notedPitch);
            minecraft.player.yRotO = notedYaw;
            minecraft.player.xRotO = notedPitch;
        }
    }

    /**
     * Juste après l'arrivée, le joueur retrouve sa capsule au bout de quelques ticks : en attendant, son avatar n'est pas
     * dessiné debout dans le vide.
     */
    @SubscribeEvent
    static void onRenderAvatar(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?, ?> event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (active && clock - since < 40 && minecraft.player != null && !(minecraft.player.getVehicle() instanceof CapsuleEntity)
                && event.getRenderState() instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState) {
            event.setCanceled(true);
        }
    }

    private static float elapsed() {
        return clock - since + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Hauteur de la Terre vue de l'orbite, en unités du ciel : celle de l'arrivée, qui rejoint celle de l'orbite. */
    static float altitude(float orbit) {
        return active ? Mth.lerp(ease(elapsed() / ALTITUDE_TICKS), fromAltitude, orbit) : orbit;
    }

    /**
     * Position du sol sous la caméra, le long de x (unités du ciel). Sans arrivée, celle que donne l'horloge
     * ({@code scroll}) ; après une montée, celle de l'arrivée, puis le défilement d'orbite, qui prend sa vitesse
     * en douceur.
     */
    static float groundX(float scroll) {
        if (!active) {
            return scroll;
        }
        float t = elapsed();
        float travelled = t < RAMP_TICKS ? t * t / (2.0F * RAMP_TICKS) : t - RAMP_TICKS / 2.0F;
        return fromX + travelled * SkyBodies.TILE / SkyBodies.SCROLL_TICKS;
    }

    /** Position du sol sous la caméra, le long de z. */
    static float groundZ() {
        return active ? fromZ : 0.0F;
    }

    /** Le Soleil : là où on le voyait en arrivant, puis à sa place d'orbite. */
    static Vector3f sun(Vector3f orbit) {
        return active ? blend(FROM_SUN, orbit, ease(elapsed() / SKY_TICKS)) : orbit;
    }

    /** La Lune, de même. */
    static Vector3f moon(Vector3f orbit) {
        return active ? blend(FROM_MOON, orbit, ease(elapsed() / SKY_TICKS)) : orbit;
    }

    /** Vrai si l'on est arrivé en orbite au bout d'une montée, sans coupure. */
    static boolean arrived() {
        return active;
    }

    /** Ce qui s'était séparé de la capsule avant l'arrivée, s'il s'éloigne encore ; sinon {@code null}. */
    public static com.orbitalis.phase1.spaceport.RocketShape separatedShape() {
        return active && separated != null && separationAge >= 0.0F ? separated : null;
    }

    /** Rang du premier tronçon de ce qui s'était séparé. */
    public static int separatedFrom() {
        return separatedFrom;
    }

    /** Temps écoulé depuis cette séparation, en ticks. */
    public static float separationAge() {
        return separationAge + elapsed();
    }

    /** Les relevés du sol survolé à l'arrivée. */
    static PlanetSurface.Site site() {
        return active ? site : null;
    }

    private static Vector3f blend(Vector3f from, Vector3f to, float t) {
        Vector3f mixed = new Vector3f(from).normalize().lerp(new Vector3f(to).normalize(), t);
        return mixed.lengthSquared() < 1.0E-6F ? new Vector3f(to) : mixed.normalize();
    }
}
