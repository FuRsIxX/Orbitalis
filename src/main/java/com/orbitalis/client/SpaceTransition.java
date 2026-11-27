package com.orbitalis.client;

import org.joml.Vector3f;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.orbitalis.Orbitalis;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Passage progressif de l'air à l'espace, au-dessus de la Terre : en montant, on arrive dans le ciel de l'orbite sans
 * rien voir changer d'un coup.
 * <ul>
 * <li><b>Le ciel</b> fonce : du bleu du jour au bleu profond de la haute atmosphère, puis au noir. L'horizon garde plus
 * longtemps sa lueur bleue.</li>
 * <li><b>Les étoiles de l'espace</b> paraissent en plein jour, avec la Voie lactée ; le Soleil et la Lune du jeu laissent
 * la place à ceux du ciel de l'espace, au même endroit.</li>
 * <li><b>La Terre vue d'en haut</b> prolonge le terrain au-delà de la distance d'affichage : le vrai sol de la région
 * (voir {@link PlanetSurface}), sur une planète qui s'arrondit à mesure qu'on s'élève, avec sa brume, ses nuages et le
 * liseré bleu de l'atmosphère. Les nuages du jeu s'effacent quand on passe au-dessus.</li>
 * <li><b>Le terrain du monde</b>, de plus en plus petit sous soi, s'efface enfin sous elle : tout en haut, tout ce
 * qu'on voit est le ciel de l'espace, le même que celui de l'orbite. La capsule peut alors y passer sans que rien ne se
 * voie (voir {@link OrbitArrival}).</li>
 * </ul>
 * Seule la hauteur de la caméra compte : la montée d'une fusée comme la descente d'une capsule passent par les mêmes
 * images. Avec un pack de shaders actif, seules les couleurs du ciel changent.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class SpaceTransition {
    /** Hauteur où le ciel commence à foncer, et hauteur où il est tout à fait celui de l'espace, en blocs. */
    private static final double FROM = 220.0;
    private static final double TO = 800.0;
    /** Hauteurs où la Terre vue d'en haut paraît au-delà du terrain du monde, en blocs. */
    private static final double EARTH_FROM = 150.0;
    private static final double EARTH_TO = 270.0;
    /** Hauteurs où le terrain du monde s'efface sous elle, en blocs. */
    private static final double COVER_FROM = 560.0;
    private static final double COVER_TO = 770.0;
    /**
     * Distance de la caméra où la Terre est ramenée pour couvrir le terrain, en blocs : plus loin que toute fusée vue de
     * l'extérieur, bien plus près que le sol.
     */
    private static final float COVER_DISTANCE = 220.0F;
    /** Le bleu profond de la haute atmosphère, par lequel passe le ciel avant le noir. */
    private static final int HIGH_SKY = 0xFF0A1C4E;

    /**
     * La Terre posée par-dessus le terrain : sans test de profondeur, en transparence, pendant qu'elle le recouvre ; puis,
     * tout à fait opaque, elle écrit sa profondeur, et l'eau, les nuages et le reste du monde lointain passent derrière.
     * Ce qui est près (la fusée, la capsule, leurs flammes) se dessine encore devant.
     */
    static final RenderPipeline COVER_BLEND = cover("earth_cover", false);
    static final RenderPipeline COVER_DEPTH = cover("earth_cover_depth", true);

    /** Les angles du Soleil et de la Lune du jeu à cette image, relevés avant qu'on ne les cache. */
    private static float sunAngle;
    private static float moonAngle;

    private SpaceTransition() {
    }

    private static RenderPipeline cover(String name, boolean depth) {
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                .withLocation(Orbitalis.id("pipeline/" + name))
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, depth))
                .build();
    }

    @SubscribeEvent
    static void registerPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(COVER_BLEND);
        event.registerPipeline(COVER_DEPTH);
    }

    private static float smooth(double value, double from, double to) {
        float t = (float) Mth.clamp((value - from) / (to - from), 0.0, 1.0);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Part du chemin vers l'espace, de 0 (au sol) à 1 (dans le noir), à cette hauteur. */
    public static float share(double height) {
        return smooth(height, FROM, TO);
    }

    /**
     * Hauteur vue depuis la caméra, en blocs : la sienne ; ou, pendant une montée, celle du vol calculé si elle est plus
     * grande. Au-delà de ce qu'on voit monter dans le monde, la fusée gagne de l'altitude bien plus vite qu'elle ne
     * s'y élève : le ciel d'en haut suit l'altitude des instruments, à seize blocs par kilomètre.
     */
    static double seenHeight(Camera camera) {
        Minecraft minecraft = Minecraft.getInstance();
        double height = camera.position().y;
        com.orbitalis.phase2.flight.CapsuleEntity cabin = PilotControls.cabin();
        if (cabin != null && minecraft.level != null) {
            float km = cabin.flightKm();
            if (km > 0.0F) {
                height = Math.max(height, minecraft.level.getSeaLevel() + km * com.orbitalis.phase1.spaceport.FlightProfile.BLOCKS_PER_KM);
            }
        }
        return height;
    }

    /** Vrai si la caméra est au-dessus de l'Overworld. */
    private static boolean overworld(Minecraft minecraft) {
        return minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD;
    }

    /** La même part, pour la caméra, là où elle se trouve ; 0 hors de la Terre. */
    private static float share(Camera camera) {
        return overworld(Minecraft.getInstance()) ? share(seenHeight(camera)) : 0.0F;
    }

    /** Part du Soleil et de la Lune de l'espace, qui prennent la place de ceux du jeu. */
    private static float swap(float share) {
        return Mth.clamp((share - 0.2F) / 0.4F, 0.0F, 1.0F);
    }

    /** Une direction du ciel, donnée par un angle du jeu (celui du Soleil ou de la Lune). */
    private static Vector3f celestial(float angle) {
        return new Vector3f(0.0F, 1.0F, 0.0F).rotateX(angle).rotateY(-Mth.HALF_PI);
    }

    @SubscribeEvent
    static void onSky(ExtractLevelRenderStateEvent event) {
        float share = share(event.getCamera());
        SkyRenderState sky = event.getRenderState().skyRenderState;
        sunAngle = sky.sunAngle;
        moonAngle = sky.moonAngle;
        if (share <= 0.0F) {
            return;
        }
        // Le zénith fonce le premier : bleu profond à mi-chemin, noir aux trois quarts.
        float deep = Mth.clamp(share / 0.5F, 0.0F, 1.0F);
        float black = Mth.clamp((share - 0.4F) / 0.5F, 0.0F, 1.0F);
        sky.skyColor = ARGB.srgbLerp(black, ARGB.srgbLerp(deep, sky.skyColor, HIGH_SKY), 0xFF000000);
        // Plus de pluie, plus de lever de soleil rougeoyant au-dessus de l'air.
        sky.rainBrightness = Mth.lerp(share, sky.rainBrightness, 1.0F);
        sky.sunriseAndSunsetColor = ARGB.srgbLerp(share, sky.sunriseAndSunsetColor, sky.sunriseAndSunsetColor & 0x00FFFFFF);
        if (SpaceSky.shadersActive()) {
            // Le pack de shaders garde le ciel du jeu : ses étoiles en plein jour, faute des nôtres.
            sky.starBrightness = Math.max(sky.starBrightness, share * share * 0.6F);
            return;
        }
        // Le Soleil, la Lune et les étoiles du jeu laissent la place à ceux de l'espace (voir onAfterSky).
        float swap = swap(share);
        sky.rainBrightness *= 1.0F - swap;
        sky.starBrightness *= 1.0F - swap;
        // Les nuages du jeu s'effacent quand on passe au-dessus d'eux : la Terre vue d'en haut a les siens.
        float clouds = 1.0F - smooth(seenHeight(event.getCamera()), 200.0, 330.0);
        int color = event.getRenderState().cloudColor;
        event.getRenderState().cloudColor = ARGB.color(Math.round(ARGB.alpha(color) * clouds), color);
    }

    @SubscribeEvent
    static void onFog(ViewportEvent.ComputeFogColor event) {
        float share = share(event.getCamera());
        if (share <= 0.0F) {
            return;
        }
        // L'horizon bleuit (le rouge et le vert s'en vont, le bleu reste), puis s'assombrit un peu tout en haut,
        // sans s'éteindre : c'est la Terre, qu'on voit toujours sous soi.
        float tint = Mth.clamp(share / 0.6F, 0.0F, 1.0F);
        float out = 1.0F - 0.92F * Mth.clamp((share - 0.55F) / 0.45F, 0.0F, 1.0F);
        event.setRed(event.getRed() * Mth.lerp(tint, 1.0F, 0.22F) * out);
        event.setGreen(event.getGreen() * Mth.lerp(tint, 1.0F, 0.42F) * out);
        event.setBlue(event.getBlue() * Mth.lerp(tint, 1.0F, 0.85F) * out);
    }

    @SubscribeEvent
    static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!overworld(minecraft) || SpaceSky.shadersActive()) {
            return;
        }
        // En altitude, le terrain ne se perd plus dans la brume au bord de la distance d'affichage : au-delà, c'est la
        // Terre vue d'en haut qui le prolonge.
        float far = smooth(seenHeight(event.getCamera()), EARTH_FROM, EARTH_TO);
        if (far <= 0.0F) {
            return;
        }
        float stretch = Mth.lerp(far, 1.0F, 30.0F);
        var fog = event.getFogData();
        fog.renderDistanceStart *= stretch;
        fog.renderDistanceEnd *= stretch;
        fog.environmentalStart *= stretch;
        fog.environmentalEnd *= stretch;
    }

    /** Ce qu'il faut pour dessiner la Terre d'en haut depuis la caméra : altitude, sol sous soi, relevés. */
    private record Above(double height, float altitude, float x, float z, PlanetSurface.Site site) {
        static Above of(Minecraft minecraft, Camera camera) {
            double sea = minecraft.level.getSeaLevel();
            double height = SpaceTransition.seenHeight(camera);
            float altitude = (float) Math.max(0.05, (height - sea) / SkyBodies.BLOCKS_PER_UNIT);
            double cx = camera.position().x;
            double cz = camera.position().z;
            PlanetSurface.Site site = PlanetSurface.nearest(cx, cz);
            double ox = site != null ? site.table.getX() : 0.0;
            double oz = site != null ? site.table.getZ() : 0.0;
            return new Above(height, altitude, (float) ((cx - ox) / SkyBodies.BLOCKS_PER_UNIT), (float) ((cz - oz) / SkyBodies.BLOCKS_PER_UNIT), site);
        }
    }

    @SubscribeEvent
    static void onAfterSky(RenderLevelStageEvent.AfterSky event) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.mainCamera();
        if (!overworld(minecraft) || SpaceSky.shadersActive()) {
            return;
        }
        double height = seenHeight(camera);
        float share = share(height);
        float earth = smooth(height, EARTH_FROM, EARTH_TO);
        if (share <= 0.0F && earth <= 0.0F) {
            return;
        }
        Above above = Above.of(minecraft, camera);
        // Juste après un retour d'orbite, le Soleil et la Lune partent de là où on les voyait en orbite.
        Vector3f sun = EarthReturn.sun(celestial(sunAngle));
        Vector3f moon = EarthReturn.moon(celestial(moonAngle));
        SkyBodies.patchFade = EarthReturn.groundFade();
        // Les étoiles de l'espace, le Soleil et la Lune, là où le jeu les met.
        SpaceSky.INSTANCE.drawStars(false, false, (float) Math.pow(share, 1.5), COVER_BLEND);
        float swap = swap(share);
        SpaceSky.INSTANCE.drawSun(sun, 0, swap, COVER_BLEND);
        SkyBodies.moonFromAbove(minecraft, moon, swap);
        // La Terre d'en haut, derrière le terrain du monde, qu'elle prolonge.
        SkyBodies.earthFromAbove(minecraft, above.altitude(), above.x(), above.z(), sun, above.site(), earth, 0.0F, COVER_BLEND, null);
        SkyBodies.patchFade = 1.0F;
        OrbitArrival.note(height, above.altitude(), above.x(), above.z(), sun, moon, above.site());
    }

    @SubscribeEvent
    static void onAfterOpaqueBlocks(RenderLevelStageEvent.AfterOpaqueBlocks event) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.mainCamera();
        if (!overworld(minecraft) || SpaceSky.shadersActive()) {
            return;
        }
        float cover = smooth(seenHeight(camera), COVER_FROM, COVER_TO);
        if (cover <= 0.0F) {
            return;
        }
        // Le terrain, devenu tout petit sous soi, s'efface sous la Terre vue d'en haut.
        Above above = Above.of(minecraft, camera);
        SkyBodies.patchFade = EarthReturn.groundFade();
        SkyBodies.earthFromAbove(minecraft, above.altitude(), above.x(), above.z(), EarthReturn.sun(celestial(sunAngle)), above.site(), cover,
                COVER_DISTANCE, cover >= 0.999F ? COVER_DEPTH : COVER_BLEND, event.getModelViewMatrix());
        SkyBodies.patchFade = 1.0F;
    }
}
