package com.orbitalis.client;

import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.orbitalis.phase2.survival.SpaceRules;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;

/**
 * Les astres du ciel de l'espace, dessinés avec lui : comme la lune du jeu, ils sont infiniment loin, derrière tout ce
 * qui est dans le monde (la station, le relief), jamais devant.
 * <ul>
 * <li><b>La planète sous l'orbite.</b> Une calotte de sphère, vue d'en haut : son horizon est courbe, et son bord est
 * le vrai horizon, à une vingtaine de degrés sous l'horizontale. Le sol est fait de pixels nets, à la manière du jeu :
 * des océans plus ou moins profonds, des côtes turquoise, des plaines, des forêts, des déserts, des montagnes ombrées
 * par le relief, des banquises. Il défile lentement sous la station, comme sous un satellite. Par-dessus, une couche
 * de nuages en cubes dérive un peu plus vite ; vers l'horizon, la brume bleue s'épaissit, et au-delà luit le mince
 * liseré de l'atmosphère. Sous l'orbite de Proxima, c'est Proxima b : des déserts rouille, une végétation sombre, des
 * glaces.</li>
 * <li><b>Les astres dans le ciel.</b> Depuis l'orbite, la Lune ; depuis la Lune, la planète bleue ; depuis Europe,
 * Jupiter et ses bandes. Chacun a son côté jour et son côté nuit, et la taille d'un astre du ciel du jeu.</li>
 * </ul>
 * Toutes les images sont peintes ici, une fois, au premier affichage.
 */
final class SkyBodies {
    /** Altitude de la station au-dessus de la planète, et rayon de celle-ci, en unités du ciel. */
    static final float ALTITUDE = 9.0F;
    static final float RADIUS = 150.0F;
    /** Rayon de la Terre, en km. */
    static final double EARTH_RADIUS_KM = 6_371.0;
    /** Largeur d'une répétition de l'image du sol (512 pixels), en unités du ciel : un pixel fait un peu moins d'un quart. */
    static final float TILE = 120.0F;
    /** Taille de l'image du sol : assez grande pour qu'on ne la voie pas se répéter d'un horizon à l'autre. */
    private static final int GROUND = 512;
    /** Temps que met le sol à défiler d'une image entière, en ticks : six minutes. */
    static final float SCROLL_TICKS = 7_200.0F;
    private static final int RINGS = 40;
    private static final int SEGMENTS = 72;
    /** Distance des astres du ciel, la même que celle des étoiles. */
    private static final float SKY = 100.0F;

    private static DynamicTexture earth;
    private static DynamicTexture proxima;
    private static DynamicTexture trappist;
    private static DynamicTexture kepler;
    private static DynamicTexture tarantula;
    private static DynamicTexture milkyWay;
    private static DynamicTexture clouds;
    private static DynamicTexture white;
    private static DynamicTexture earthDisc;
    private static DynamicTexture moonDisc;
    private static DynamicTexture jupiterDisc;

    private SkyBodies() {
    }

    /** Dessine les astres du monde où est le joueur, s'il y en a. */
    static void render(Minecraft minecraft, Vector3f sun) {
        if (minecraft.level == null) {
            return;
        }
        var level = minecraft.level;
        float time = level.getGameTime();
        // Le sol défile sous l'orbite, comme sous un satellite.
        float scroll = time / SCROLL_TICKS * TILE;
        if (SpaceRules.isProximaOrbit(level)) {
            planetBelow(minecraft, proximaTexture(), scroll, 0.0F, time, sun, 0xFF8A70, 0xFFB09A, null);
        } else if (SpaceRules.isTrappistOrbit(level)) {
            planetBelow(minecraft, trappistTexture(), scroll, 0.0F, time, sun, 0xC890A8, 0xE8B8C8, null);
        } else if (SpaceRules.isKeplerOrbit(level)) {
            planetBelow(minecraft, keplerTexture(), scroll, 0.0F, time, sun, 0xD8C890, 0xF0E4B8, null);
        } else if (SpaceRules.isTarantulaOrbit(level)) {
            // Notre Galaxie, haute dans le ciel, puis la planète.
            DynamicTexture galaxy = milkyWayTexture();
            if (galaxy != null) {
                disc(minecraft, galaxy, new Vector3f(-0.2F, 0.55F, -0.8F), 34.0F);
            }
            planetBelow(minecraft, tarantulaTexture(), scroll, 0.0F, time, sun, 0xC8A0D8, 0xE8C8F0, null);
        } else if (SpaceRules.isOrbit(level)) {
            // La Lune, haute dans le ciel, puis la Terre. Juste après une montée, elle est encore vue d'un peu plus
            // haut, ou d'un peu plus bas, et son sol est la vraie région survolée (voir OrbitArrival).
            Vector3f moon = OrbitArrival.moon(MOON_FROM_ORBIT);
            disc(minecraft, moonTexture(), moon, 4.5F);
            altitude = OrbitArrival.altitude(ALTITUDE);
            float gx = OrbitArrival.groundX(scroll);
            float gz = OrbitArrival.groundZ();
            PlanetSurface.Site site = OrbitArrival.site();
            com.orbitalis.phase2.flight.CapsuleEntity cabin = EarthReturn.descending();
            if (cabin != null) {
                // La descente vers la Terre : elle grandit, et son sol glisse jusqu'à celui du point d'arrivée.
                altitude = (float) (cabin.flightKm() * RADIUS / EARTH_RADIUS_KM);
                float progress = EarthReturn.progress(cabin);
                PlanetSurface.Site below = PlanetSurface.nearest(cabin.getX(), cabin.getZ());
                double ox = below != null ? below.table.getX() : 0.0;
                double oz = below != null ? below.table.getZ() : 0.0;
                gx = EarthReturn.glide(gx, (float) ((cabin.getX() - ox) / BLOCKS_PER_UNIT), progress);
                gz = EarthReturn.glide(gz, (float) ((cabin.getZ() - oz) / BLOCKS_PER_UNIT), progress);
                patchFade = 1.0F - progress;
                EarthReturn.note(sun, moon);
            }
            planetBelow(minecraft, earthTexture(), gx, gz, time, sun, 0x8FC4FF, 0xC8E4FF, site);
            altitude = ALTITUDE;
            patchFade = 1.0F;
        } else if (SpaceRules.isMoon(level)) {
            disc(minecraft, earthDiscTexture(), new Vector3f(0.3F, 0.72F, 0.62F), 8.0F);
        } else if (SpaceRules.isEuropa(level)) {
            disc(minecraft, jupiterTexture(), new Vector3f(-0.66F, 0.3F, 0.69F), 13.0F);
        }
    }

    // ------------------------------------------------------------------
    // La planète sous l'orbite
    // ------------------------------------------------------------------

    /** Direction de la Lune vue de l'orbite terrestre. */
    static final Vector3f MOON_FROM_ORBIT = new Vector3f(-0.45F, 0.62F, -0.64F);
    /**
     * Blocs du monde par unité du ciel : la planète du ciel est le monde lui-même, à l'échelle du vol (seize blocs par
     * kilomètre, celle de la montée visible ; voir {@code FlightProfile.BLOCKS_PER_KM}), sur une Terre de 6 371 km de
     * rayon. L'orbite ({@link #ALTITUDE}) est alors à 382 km : la Terre vue d'en haut, le vrai sol et les instruments
     * parlent de la même altitude.
     */
    static final double BLOCKS_PER_UNIT = com.orbitalis.phase1.spaceport.FlightProfile.BLOCKS_PER_KM * EARTH_RADIUS_KM / RADIUS;

    /** Comment la planète est dessinée cette fois-ci : altitude (unités du ciel), opacité, distance, pipeline et vue. */
    private static float altitude = ALTITUDE;
    private static float opacity = 1.0F;
    private static float distance;
    /** Opacité des relevés du vrai sol, par-dessus la planète (ils s'effacent ou paraissent en fondu). */
    static float patchFade = 1.0F;
    private static com.mojang.blaze3d.pipeline.RenderPipeline pipeline = RenderPipelines.END_SKY;
    private static org.joml.Matrix4fc view;

    /**
     * La Terre sous soi, vue d'au-dessus de l'Overworld (voir {@link SpaceTransition}) : à cette altitude, le sol à sa
     * place dans le monde ({@code gx}, {@code gz} : la caméra, en unités du ciel depuis le pas de tir des relevés).
     * {@code distance} 0 : dans le ciel, derrière tout ; sinon la calotte est ramenée à cette distance de la caméra (en
     * blocs), avec ce pipeline et cette vue, pour couvrir le terrain du monde.
     */
    static void earthFromAbove(Minecraft minecraft, float altitude, float gx, float gz, Vector3f sun, PlanetSurface.Site site, float opacity,
            float distance, com.mojang.blaze3d.pipeline.RenderPipeline pipeline, org.joml.Matrix4fc view) {
        if (opacity <= 0.002F || minecraft.level == null) {
            return;
        }
        SkyBodies.altitude = altitude;
        SkyBodies.opacity = opacity;
        SkyBodies.distance = distance;
        SkyBodies.pipeline = pipeline;
        SkyBodies.view = view;
        try {
            planetBelow(minecraft, earthTexture(), gx, gz, minecraft.level.getGameTime(), sun, 0x8FC4FF, 0xC8E4FF, site);
        } finally {
            SkyBodies.altitude = ALTITUDE;
            SkyBodies.opacity = 1.0F;
            SkyBodies.distance = 0.0F;
            SkyBodies.pipeline = RenderPipelines.END_SKY;
            SkyBodies.view = null;
        }
    }

    /** La Lune, dans cette direction, avec cette opacité : vue d'au-dessus de l'Overworld, comme de l'orbite. */
    static void moonFromAbove(Minecraft minecraft, Vector3f direction, float opacity) {
        if (opacity <= 0.002F) {
            return;
        }
        SkyBodies.opacity = opacity;
        SkyBodies.pipeline = SpaceTransition.COVER_BLEND;
        try {
            disc(minecraft, moonTexture(), direction, 4.5F);
        } finally {
            SkyBodies.opacity = 1.0F;
            SkyBodies.pipeline = RenderPipelines.END_SKY;
        }
    }

    /** Un point de la calotte, à l'angle {@code theta} du nadir et à l'azimut {@code phi}, sur une sphère de ce rayon. */
    private static Vector3f capPoint(float radius, float theta, float phi) {
        float above = altitude - (radius - RADIUS);
        Vector3f point = new Vector3f(radius * Mth.sin(theta) * Mth.cos(phi), -(above + radius * (1.0F - Mth.cos(theta))),
                radius * Mth.sin(theta) * Mth.sin(phi));
        // Ramenée près de la caméra, la calotte garde son dessin : seule sa profondeur change.
        return distance > 0.0F ? point.normalize(distance) : point;
    }

    /**
     * La planète sous soi. {@code gx}, {@code gz} : où est la caméra au-dessus du sol, en unités du ciel (le sol, ses
     * relevés et ses nuages s'y calent) ; {@code site} : les relevés du vrai monde, posés sur le sol, s'il y en a.
     */
    private static void planetBelow(Minecraft minecraft, DynamicTexture ground, float gx, float gz, float time, Vector3f sun, int haze, int glow,
            PlanetSurface.Site site) {
        float horizon = (float) Math.acos(RADIUS / (RADIUS + altitude));
        float du = gx / TILE;
        float dv = gz / TILE;
        // Le sol, éclairé par le Soleil ; la brume bleue s'y épaissit vers l'horizon.
        draw(minecraft, ground, cap(RADIUS, horizon, du, dv, sun, -1, 0, TILE));
        // Le vrai monde par-dessus, là où il est connu : le pays (cases de 128 blocs), la vue d'orbite (32), puis la région (6).
        if (site != null) {
            for (int slot : new int[] {PlanetSurface.COUNTRY, PlanetSurface.ORBIT, PlanetSurface.REGION}) {
                DynamicTexture image = site.texture(slot);
                if (image != null && patchFade > 0.01F) {
                    float kept = opacity;
                    opacity = kept * patchFade;
                    draw(minecraft, image, patch(site, slot, gx, gz, horizon, sun));
                    opacity = kept;
                }
            }
        }
        // Les nuages : une image deux fois plus serrée que le sol, posée sur lui, que le vent fait dériver. On ne les
        // voit en couche que d'au-dessus.
        float clouds = Mth.clamp((altitude - 0.9F) / 0.8F, 0.0F, 1.0F);
        if (clouds > 0.0F) {
            float wind = time / SCROLL_TICKS;
            float kept = opacity;
            opacity = kept * clouds;
            draw(minecraft, cloudTexture(), cap(RADIUS + 0.5F, horizon, 2.0F * du + 1.2F * wind + 0.37F, 2.0F * dv + 0.7F * wind, sun, -1, 0,
                    TILE / 2.0F));
            opacity = kept;
        }
        draw(minecraft, whiteTexture(), cap(RADIUS + 0.8F, horizon, 0.0F, 0.0F, null, haze, 1, TILE));
        // Le liseré de l'atmosphère, juste au-dessus de l'horizon.
        draw(minecraft, whiteTexture(), limb(horizon, glow));
    }

    /**
     * Un relevé du vrai monde, posé sur la calotte : une grille de 64 × 64 carreaux, chacun à sa place dans le monde,
     * ramenée sur la sphère autour du point sous la caméra. Ce qui passe l'horizon n'est pas dessiné.
     */
    private static BufferBuilder patch(PlanetSurface.Site site, int slot, float gx, float gz, float horizon, Vector3f sun) {
        int grid = 64;
        int size = com.orbitalis.phase1.spaceport.LaunchTableBlockEntity.FAR_SIZE;
        int step = site.step(slot);
        float[] edges = new float[grid + 1];
        for (int i = 0; i <= grid; i++) {
            // Bord de case, en unités du ciel depuis le pas de tir : la case n est centrée sur (n - 128) × pas.
            edges[i] = (float) (((i * size / grid) - size / 2 - 0.5) * step / BLOCKS_PER_UNIT);
        }
        Vector3f[][] points = new Vector3f[grid + 1][grid + 1];
        int[][] colors = new int[grid + 1][grid + 1];
        for (int i = 0; i <= grid; i++) {
            for (int j = 0; j <= grid; j++) {
                float dx = edges[i] - gx;
                float dz = edges[j] - gz;
                float theta = Mth.sqrt(dx * dx + dz * dz) / RADIUS;
                if (theta >= horizon) {
                    continue;
                }
                float phi = (float) Math.atan2(dz, dx);
                points[i][j] = capPoint(RADIUS, theta, phi);
                Vector3f normal = new Vector3f(Mth.sin(theta) * Mth.cos(phi), Mth.cos(theta), Mth.sin(theta) * Mth.sin(phi));
                int c = (int) ((0.55F + 0.45F * Math.max(0.0F, normal.dot(sun))) * 255);
                colors[i][j] = 0xFF000000 | c << 16 | c << 8 | c;
            }
        }
        BufferBuilder builder = new BufferBuilder(bytes(grid * grid), PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < grid; i++) {
            for (int j = 0; j < grid; j++) {
                if (points[i][j] == null || points[i + 1][j] == null || points[i + 1][j + 1] == null || points[i][j + 1] == null) {
                    continue;
                }
                float u0 = i / (float) grid;
                float u1 = (i + 1) / (float) grid;
                float v0 = j / (float) grid;
                float v1 = (j + 1) / (float) grid;
                // Dans le même sens que la calotte : la face tournée vers la caméra.
                builder.addVertex(points[i][j]).setUv(u0, v0).setColor(colors[i][j]);
                builder.addVertex(points[i][j + 1]).setUv(u0, v1).setColor(colors[i][j + 1]);
                builder.addVertex(points[i + 1][j + 1]).setUv(u1, v1).setColor(colors[i + 1][j + 1]);
                builder.addVertex(points[i + 1][j]).setUv(u1, v0).setColor(colors[i + 1][j]);
            }
        }
        return builder;
    }

    /**
     * Une calotte en anneaux. Avec une image, ses coordonnées suivent la surface (et défilent) ; sans soleil, c'est la
     * brume : une couleur, de plus en plus opaque vers le bord.
     */
    private static BufferBuilder cap(float radius, float horizon, float du, float dv, Vector3f sun, int tint, int mode, float tile) {
        BufferBuilder builder = new BufferBuilder(bytes(RINGS * SEGMENTS), PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < RINGS; i++) {
            float t0 = horizon * i / RINGS;
            float t1 = horizon * (i + 1) / RINGS;
            for (int j = 0; j < SEGMENTS; j++) {
                float p0 = Mth.TWO_PI * j / SEGMENTS;
                float p1 = Mth.TWO_PI * (j + 1) / SEGMENTS;
                // Dans le sens inverse des aiguilles d'une montre vu d'en haut : la face tournée vers la station.
                vertex(builder, radius, t0, p0, horizon, du, dv, sun, tint, mode, tile);
                vertex(builder, radius, t0, p1, horizon, du, dv, sun, tint, mode, tile);
                vertex(builder, radius, t1, p1, horizon, du, dv, sun, tint, mode, tile);
                vertex(builder, radius, t1, p0, horizon, du, dv, sun, tint, mode, tile);
            }
        }
        return builder;
    }

    private static void vertex(BufferBuilder builder, float radius, float theta, float phi, float horizon, float du, float dv, Vector3f sun,
            int tint, int mode, float tile) {
        Vector3f at = capPoint(radius, theta, phi);
        float arc = RADIUS * theta / tile;
        float u = arc * Mth.cos(phi) + du;
        float v = arc * Mth.sin(phi) + dv;
        int color;
        if (mode == 1) {
            // La brume : nulle au nadir, épaisse au ras de l'horizon.
            float edge = theta / horizon;
            color = (int) (Mth.clamp(0.75F * edge * edge * edge, 0.0F, 1.0F) * 255) << 24 | tint;
        } else {
            // Le jour : la face tournée vers le Soleil est la plus claire.
            Vector3f normal = new Vector3f(Mth.sin(theta) * Mth.cos(phi), Mth.cos(theta), Mth.sin(theta) * Mth.sin(phi));
            float light = 0.55F + 0.45F * Math.max(0.0F, normal.dot(sun));
            int c = (int) (light * 255);
            color = 0xFF000000 | c << 16 | c << 8 | c;
        }
        builder.addVertex(at.x, at.y, at.z).setUv(u, v).setColor(color);
    }

    /** Le liseré de l'atmosphère : une bande qui part de l'horizon, vive à sa base, et s'efface en montant. */
    private static BufferBuilder limb(float horizon, int glow) {
        BufferBuilder builder = new BufferBuilder(bytes(SEGMENTS * 2), PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[][] bands = {{0.0F, 1.1F, 0.85F, 0.45F}, {1.1F, 4.0F, 0.45F, 0.0F}};
        for (float[] band : bands) {
            for (int j = 0; j < SEGMENTS; j++) {
                float p0 = Mth.TWO_PI * j / SEGMENTS;
                float p1 = Mth.TWO_PI * (j + 1) / SEGMENTS;
                Vector3f a = capPoint(RADIUS, horizon, p0);
                Vector3f b = capPoint(RADIUS, horizon, p1);
                int low = (int) (band[2] * 255) << 24 | glow;
                int high = (int) (band[3] * 255) << 24 | glow;
                // La face tournée vers l'intérieur de l'anneau, où est la station.
                builder.addVertex(a.x, a.y + band[0], a.z).setUv(0.5F, 0.5F).setColor(low);
                builder.addVertex(b.x, b.y + band[0], b.z).setUv(0.5F, 0.5F).setColor(low);
                builder.addVertex(b.x, b.y + band[1], b.z).setUv(0.5F, 0.5F).setColor(high);
                builder.addVertex(a.x, a.y + band[1], a.z).setUv(0.5F, 0.5F).setColor(high);
            }
        }
        return builder;
    }

    // ------------------------------------------------------------------
    // Les astres du ciel
    // ------------------------------------------------------------------

    /** Un astre : un disque tourné vers celui qui le regarde, à sa place dans le ciel, de cette demi-largeur. */
    private static void disc(Minecraft minecraft, DynamicTexture image, Vector3f direction, float size) {
        BufferBuilder builder = new BufferBuilder(bytes(1), PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f centre = new Vector3f(direction).normalize(SKY);
        Matrix3f turn = new Matrix3f().rotateTowards(new Vector3f(centre).negate(), new Vector3f(0.0F, 1.0F, 0.0F));
        builder.addVertex(new Vector3f(size, -size, 0.0F).mul(turn).add(centre)).setUv(1.0F, 1.0F).setColor(0xFFFFFFFF);
        builder.addVertex(new Vector3f(size, size, 0.0F).mul(turn).add(centre)).setUv(1.0F, 0.0F).setColor(0xFFFFFFFF);
        builder.addVertex(new Vector3f(-size, size, 0.0F).mul(turn).add(centre)).setUv(0.0F, 0.0F).setColor(0xFFFFFFFF);
        builder.addVertex(new Vector3f(-size, -size, 0.0F).mul(turn).add(centre)).setUv(0.0F, 1.0F).setColor(0xFFFFFFFF);
        draw(minecraft, image, builder);
    }

    // ------------------------------------------------------------------
    // Dessin
    // ------------------------------------------------------------------

    private static ByteBufferBuilder bytes(int quads) {
        return new ByteBufferBuilder(DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize() * 4 * quads);
    }

    private static void draw(Minecraft minecraft, DynamicTexture image, BufferBuilder builder) {
        try (MeshData data = builder.build()) {
            if (data == null) {
                return;
            }
            int indexCount = data.drawState().indexCount();
            RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
            GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(
                    new Matrix4f(view != null ? view : RenderSystem.getModelViewStack()), new org.joml.Vector4f(1.0F, 1.0F, 1.0F, opacity));
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            GpuBuffer indexBuffer = indices.getBuffer(indexCount);
            try (GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "Orbitalis sky body", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                    RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Orbitalis sky body",
                            target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.bindTexture("Sampler0", image.getTextureView(), image.getSampler());
                pass.setVertexBuffer(0, vertices.slice());
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(indexCount, 1, 0, 0, 0);
            }
        }
    }

    // ------------------------------------------------------------------
    // Les images
    // ------------------------------------------------------------------

    static DynamicTexture texture(String name, int size, boolean repeat) {
        return new DynamicTexture(() -> "Orbitalis " + name, size, size, false) {
            {
                sampler = repeat ? RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)
                        : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            }
        };
    }

    private static DynamicTexture earthTexture() {
        if (earth == null) {
            earth = texture("planet ground", GROUND, true);
            paintGround(earth.getPixels(), GROUND, 1201L, false);
            earth.upload();
        }
        return earth;
    }

    private static DynamicTexture proximaTexture() {
        if (proxima == null) {
            proxima = texture("proxima ground", GROUND, true);
            paintGround(proxima.getPixels(), GROUND, 4201L, true);
            proxima.upload();
        }
        return proxima;
    }

    /**
     * Kepler-452b vue d'orbite : des mers et des continents, comme la planète ; ses plaines sont olive, bronze et ambre selon
     * qu'elles sont humides ou sèches, ses forêts vert sombre, ses reliefs bas, et ses pôles sous la glace.
     */
    private static DynamicTexture keplerTexture() {
        if (kepler == null) {
            kepler = texture("kepler ground", GROUND, true);
            paintKepler(kepler.getPixels(), GROUND, 4521L);
            kepler.upload();
        }
        return kepler;
    }

    private static void paintKepler(NativeImage image, int size, long seed) {
        float[] height = new float[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                float v = y / (float) size;
                float warp = fbm(u, v, 3, seed + 5, 2) - 0.5F;
                height[y * size + x] = fbm(u + warp * 0.25F, v - warp * 0.2F, 4, seed, 5);
            }
        }
        float sea = 0.5F;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float h = height[y * size + x];
                float u = x / (float) size;
                float v = y / (float) size;
                float wet = fbm(u, v, 5, seed + 11, 3);
                float cold = fbm(u, v, 2, seed + 23, 3);
                int color;
                if (cold > 0.82F) {
                    color = 0xDCE6EE;
                } else if (h < sea) {
                    float depth = (sea - h) / sea;
                    color = depth < 0.025F ? 0x4A9AA8 : depth < 0.08F ? 0x2E7A9A : depth < 0.2F ? 0x1F5A86 : 0x16406A;
                } else {
                    float land = (h - sea) / (1.0F - sea);
                    if (land < 0.02F) {
                        color = 0xC8B488;
                    } else if (land > 0.45F) {
                        color = 0x6E5E4E;
                    } else if (wet > 0.6F) {
                        color = 0x3E4A26;
                    } else if (wet > 0.5F) {
                        color = 0x5E6A2E;
                    } else if (wet > 0.42F) {
                        color = 0x7E7636;
                    } else if (wet > 0.35F) {
                        color = 0x8A6A32;
                    } else {
                        color = 0xA8823E;
                    }
                    float slope = height[Math.floorMod(y - 1, size) * size + Math.floorMod(x - 1, size)]
                            - height[Math.floorMod(y + 1, size) * size + Math.floorMod(x + 1, size)];
                    color = scale(color, Mth.clamp(1.0F + slope * 9.0F, 0.8F, 1.16F));
                }
                image.setPixel(x, y, 0xFF000000 | color);
            }
        }
    }

    /** Notre Galaxie vue de l'extérieur : l'image de particule du ciel de Tarentule b, ou rien si elle manque. */
    private static DynamicTexture milkyWayTexture() {
        if (milkyWay == null) {
            try (java.io.InputStream in = Minecraft.getInstance().getResourceManager()
                    .open(com.orbitalis.Orbitalis.id("textures/particle/milky_way.png"))) {
                milkyWay = new DynamicTexture(() -> "Orbitalis milky way", NativeImage.read(in)) {
                    {
                        sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                    }
                };
                milkyWay.upload();
            } catch (java.io.IOException missing) {
                return null;
            }
        }
        return milkyWay;
    }

    /** Tarentule b vue d'orbite : le sol d'un monde sec, comme celui de Proxima b, viré au rose et au violet. */
    private static DynamicTexture tarantulaTexture() {
        if (tarantula == null) {
            tarantula = texture("tarantula ground", GROUND, true);
            NativeImage image = tarantula.getPixels();
            paintGround(image, GROUND, 1600L, true);
            for (int y = 0; y < GROUND; y++) {
                for (int x = 0; x < GROUND; x++) {
                    int argb = image.getPixel(x, y);
                    int r = argb >> 16 & 0xFF;
                    int g = argb >> 8 & 0xFF;
                    int b = argb & 0xFF;
                    int grey = (r + g + b) / 3;
                    image.setPixel(x, y, 0xFF000000 | Math.min(255, grey + 40) << 16 | Math.max(0, grey - 10) << 8 | Math.min(255, grey + 30));
                }
            }
            tarantula.upload();
        }
        return tarantula;
    }

    private static DynamicTexture trappistTexture() {
        if (trappist == null) {
            trappist = texture("trappist ground", GROUND, true);
            paintOcean(trappist.getPixels(), GROUND, 3901L);
            trappist.upload();
        }
        return trappist;
    }

    /**
     * Le sol d'un monde-océan, vu d'orbite (TRAPPIST-1 e) : une mer presque sans fin, bleu sombre, plus claire sur les hauts
     * fonds ; des îles de mousse vert-bleu bordées de sable pâle ; des glaces aux pôles du froid.
     */
    private static void paintOcean(NativeImage image, int size, long seed) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                float v = y / (float) size;
                float warp = fbm(u, v, 3, seed + 5, 2) - 0.5F;
                float h = fbm(u + warp * 0.25F, v - warp * 0.2F, 4, seed, 5);
                float cold = fbm(u, v, 2, seed + 23, 3);
                float sea = 0.7F;
                int color;
                if (cold > 0.8F) {
                    color = 0xDCE6EE;
                } else if (h < sea) {
                    float depth = (sea - h) / sea;
                    color = depth < 0.02F ? 0x3E8A96 : depth < 0.07F ? 0x2A6A82 : depth < 0.2F ? 0x1E4E6E : 0x16385A;
                } else {
                    float land = (h - sea) / (1.0F - sea);
                    color = land < 0.04F ? 0xB8A6A0 : land < 0.3F ? 0x2E6A5E : land < 0.55F ? 0x275A50 : 0x4A5660;
                }
                image.setPixel(x, y, 0xFF000000 | color);
            }
        }
    }

    private static DynamicTexture cloudTexture() {
        if (clouds == null) {
            clouds = texture("planet clouds", 256, true);
            NativeImage image = clouds.getPixels();
            for (int y = 0; y < 256; y++) {
                for (int x = 0; x < 256; x++) {
                    float c = cloudDensity(x, y);
                    if (c < 0.6F) {
                        image.setPixel(x, y, 0);
                        continue;
                    }
                    // Deux épaisseurs franches, à la manière des nuages du jeu, et un dessous gris du côté de l'ombre.
                    boolean thick = c > 0.66F;
                    float under = cloudDensity(x + 1, y + 1);
                    int shade = under < 0.6F ? 214 : thick ? 250 : 236;
                    int alpha = thick ? 235 : 150;
                    image.setPixel(x, y, alpha << 24 | shade << 16 | shade << 8 | Math.min(255, shade + 6));
                }
            }
            clouds.upload();
        }
        return clouds;
    }

    private static float cloudDensity(int x, int y) {
        float u = Math.floorMod(x, 256) / 256.0F;
        float v = Math.floorMod(y, 256) / 256.0F;
        float warp = fbm(u, v, 4, 77L, 2) - 0.5F;
        return fbm(u + warp * 0.15F, v * 1.0F, 8, 91L, 4);
    }

    private static DynamicTexture whiteTexture() {
        if (white == null) {
            white = texture("sky white", 4, false);
            NativeImage image = white.getPixels();
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    image.setPixel(x, y, 0xFFFFFFFF);
                }
            }
            white.upload();
        }
        return white;
    }

    /**
     * Le sol d'une planète, en pixels nets : l'altitude, l'humidité et la température tirées de bruits qui se
     * répètent sans couture ; l'océan selon sa profondeur, le rivage, puis les terres selon leur climat, ombrées par
     * leur relief (la lumière vient du nord-ouest).
     */
    private static void paintGround(NativeImage image, int size, long seed, boolean red) {
        float[] height = new float[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = x / (float) size;
                float v = y / (float) size;
                float warp = fbm(u, v, 3, seed + 5, 2) - 0.5F;
                height[y * size + x] = fbm(u + warp * 0.25F, v - warp * 0.2F, 4, seed, 5);
            }
        }
        float sea = red ? 0.47F : 0.53F;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float h = height[y * size + x];
                float u = x / (float) size;
                float v = y / (float) size;
                float wet = fbm(u, v, 5, seed + 11, 3);
                float cold = fbm(u, v, 2, seed + 23, 3);
                int color;
                if (h < sea) {
                    float depth = (sea - h) / sea;
                    if (cold > (red ? 0.7F : 0.84F)) {
                        color = depth < 0.08F ? 0xDCE8F0 : 0xC7D9E6;
                    } else if (red) {
                        color = depth < 0.03F ? 0x3D7F86 : depth < 0.1F ? 0x24606E : depth < 0.25F ? 0x174656 : 0x0E3442;
                    } else {
                        color = depth < 0.025F ? 0x45B8C9 : depth < 0.08F ? 0x2C8CC6 : depth < 0.2F ? 0x1F69AE : 0x164C8A;
                    }
                } else {
                    float land = (h - sea) / (1.0F - sea);
                    if (land < 0.025F) {
                        color = red ? 0xB98A5E : 0xE2D49C;
                    } else if (land > 0.5F || cold > 0.8F) {
                        color = land > 0.62F || cold > 0.8F ? 0xEEF3F7 : red ? 0x6E5A54 : 0x8C857A;
                    } else if (red) {
                        color = wet > 0.58F ? 0x3A1F2E : wet > 0.5F ? 0x5A2A2A : wet > 0.4F ? 0x8C4A2E : 0xA8633A;
                    } else if (cold > 0.62F) {
                        color = wet > 0.5F ? 0x3F6448 : 0x8E9E86;
                    } else if (wet < 0.4F) {
                        color = cold < 0.42F ? 0xD9C38A : 0xBFAE6A;
                    } else if (wet < 0.5F) {
                        color = 0x79A84A;
                    } else if (wet < 0.6F) {
                        color = 0x4E8A36;
                    } else {
                        color = 0x2F6B2A;
                    }
                    // Le relief : plus clair face à la lumière, plus sombre derrière.
                    float slope = height[Math.floorMod(y - 1, size) * size + Math.floorMod(x - 1, size)]
                            - height[Math.floorMod(y + 1, size) * size + Math.floorMod(x + 1, size)];
                    color = scale(color, Mth.clamp(1.0F + slope * 9.0F, 0.78F, 1.18F));
                }
                image.setPixel(x, y, 0xFF000000 | color);
            }
        }
    }

    /** La planète bleue vue de la Lune : un disque, son côté nuit, ses nuages et le liseré de son atmosphère. */
    private static DynamicTexture earthDiscTexture() {
        if (earthDisc == null) {
            earthDisc = texture("earth disc", 64, false);
            NativeImage ground = new NativeImage(256, 256, false);
            paintGround(ground, 256, 1201L, false);
            NativeImage image = earthDisc.getPixels();
            paintSphere(image, 64, (lon, lat) -> {
                int base = ground.getPixel(Math.floorMod((int) (lon / Mth.TWO_PI * 256 * 2), 256), Math.floorMod((int) ((lat / Mth.PI + 0.5F) * 256), 256));
                float cloud = cloudDensity((int) (lon / Mth.TWO_PI * 512), (int) ((lat / Mth.PI + 0.5F) * 256));
                if (Math.abs(lat) > 1.2F) {
                    base = 0xFFEEF3F7;
                }
                return cloud > 0.6F ? 0xFFF4F7FA : base;
            }, 0x8FC4FF, new Vector3f(-0.75F, 0.25F, 0.6F));
            ground.close();
            earthDisc.upload();
        }
        return earthDisc;
    }

    /** La Lune vue de l'orbite : un gris de poussière, ses mers sombres et ses cratères. */
    private static DynamicTexture moonTexture() {
        if (moonDisc == null) {
            moonDisc = texture("moon disc", 48, false);
            paintSphere(moonDisc.getPixels(), 48, (lon, lat) -> {
                float u = lon / Mth.TWO_PI;
                float v = lat / Mth.PI + 0.5F;
                float mare = fbm(u, v, 3, 311L, 3);
                float crater = fbm(u, v, 12, 313L, 2);
                int grey = mare > 0.56F ? 0x8A8C90 : crater > 0.66F ? 0xB9BBBE : 0xA6A8AC;
                return 0xFF000000 | grey;
            }, -1, new Vector3f(0.7F, 0.3F, 0.65F));
            moonDisc.upload();
        }
        return moonDisc;
    }

    /** Jupiter vue d'Europe : ses bandes crème, ocre et brunes, ondulées, et sa grande tache rouge. */
    private static DynamicTexture jupiterTexture() {
        if (jupiterDisc == null) {
            jupiterDisc = texture("jupiter disc", 96, false);
            int[] bands = {0xE9DCC4, 0xC9A27A, 0xF2E8D6, 0xB7835A, 0xEADBC0, 0xA9704C, 0xF0E4CC, 0xC79C72, 0xE4D3B6};
            paintSphere(jupiterDisc.getPixels(), 96, (lon, lat) -> {
                float u = lon / Mth.TWO_PI;
                float v = lat / Mth.PI + 0.5F;
                float wave = (fbm(u * 2.0F, v, 6, 521L, 3) - 0.5F) * 0.05F;
                int band = Mth.clamp((int) ((v + wave) * bands.length), 0, bands.length - 1);
                // La grande tache rouge, au sud, dans sa bande.
                float du = (float) Math.atan2(Math.sin(lon - 0.6F), Math.cos(lon - 0.6F));
                float dv = lat + 0.38F;
                if ((du * du) / 0.06F + (dv * dv) / 0.012F < 1.0F) {
                    return 0xFFC0603E;
                }
                return 0xFF000000 | bands[band];
            }, -1, new Vector3f(-0.6F, 0.2F, 0.78F));
            jupiterDisc.upload();
        }
        return jupiterDisc;
    }

    private interface Surface {
        int at(float longitude, float latitude);
    }

    /**
     * Peint une sphère vue de face : chaque pixel du disque retrouve son point de la sphère, en longitude et latitude ;
     * la lumière vient de {@code light} (vers la vue : z), le côté nuit s'assombrit ; avec une atmosphère, son liseré
     * bleu entoure le disque.
     */
    private static void paintSphere(NativeImage image, int size, Surface surface, int atmosphere, Vector3f light) {
        light.normalize();
        float half = size / 2.0F;
        float body = atmosphere >= 0 ? half - 2.5F : half - 0.5F;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5F - half) / body;
                float dy = (half - y - 0.5F) / body;
                float r2 = dx * dx + dy * dy;
                if (r2 > 1.0F) {
                    // Hors du disque : le liseré de l'atmosphère, puis le vide.
                    float out = (Mth.sqrt(r2) - 1.0F) * body;
                    if (atmosphere >= 0 && out < 2.0F) {
                        int alpha = out < 1.0F ? 150 : 60;
                        image.setPixel(x, y, alpha << 24 | atmosphere);
                    } else {
                        image.setPixel(x, y, 0);
                    }
                    continue;
                }
                float dz = Mth.sqrt(1.0F - r2);
                float lat = (float) Math.asin(dy);
                float lon = (float) Math.atan2(dx, dz);
                int color = surface.at(lon, lat);
                float lit = dx * light.x + dy * light.y + dz * light.z;
                // Le terminateur est franc, comme sur un astre sans brume : trois paliers, puis la nuit.
                float shade = lit > 0.35F ? 1.0F : lit > 0.1F ? 0.82F : lit > -0.05F ? 0.5F : 0.13F;
                color = scale(color & 0xFFFFFF, shade);
                if (atmosphere >= 0 && r2 > 0.82F && lit > -0.05F) {
                    color = mix(color, atmosphere, (r2 - 0.82F) / 0.18F * 0.6F);
                }
                image.setPixel(x, y, 0xFF000000 | color);
            }
        }
    }

    // ------------------------------------------------------------------
    // Bruits et couleurs
    // ------------------------------------------------------------------

    /** Bruit de valeur qui se répète tous les {@code period} pas (u et v de 0 à 1 font une période entière). */
    private static float value(float u, float v, int period, long seed) {
        float x = u * period;
        float y = v * period;
        int x0 = Mth.floor(x);
        int y0 = Mth.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = lattice(x0, y0, period, seed);
        float b = lattice(x0 + 1, y0, period, seed);
        float c = lattice(x0, y0 + 1, period, seed);
        float d = lattice(x0 + 1, y0 + 1, period, seed);
        return Mth.lerp(fy, Mth.lerp(fx, a, b), Mth.lerp(fx, c, d));
    }

    private static float lattice(int x, int y, int period, long seed) {
        long h = Math.floorMod(x, period) * 73_856_093L ^ Math.floorMod(y, period) * 19_349_663L ^ seed * 83_492_791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    /** Somme de bruits de plus en plus fins, chacun deux fois plus fin et moitié moins fort que le précédent. */
    private static float fbm(float u, float v, int period, long seed, int octaves) {
        float sum = 0.0F;
        float amplitude = 0.5F;
        float total = 0.0F;
        for (int k = 0; k < octaves; k++) {
            sum += value(u, v, period << k, seed + k) * amplitude;
            total += amplitude;
            amplitude *= 0.5F;
        }
        return sum / total;
    }

    private static int scale(int rgb, float factor) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * factor));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * factor));
        int b = Math.min(255, (int) ((rgb & 255) * factor));
        return r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | bl;
    }
}
