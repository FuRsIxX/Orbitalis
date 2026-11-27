package com.orbitalis.client;

import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.orbitalis.Orbitalis;
import com.orbitalis.core.network.FlightPathPayload;
import com.orbitalis.phase1.spaceport.LaunchTableBlockEntity;
import com.orbitalis.phase2.flight.CapsuleEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Le couloir de vol : quand le pilote tient lui-même la fusée (touche de pilotage manuel), la trajectoire idéale de la
 * montée se dessine dans le ciel en une traînée de lumière à suivre, sur une douzaine de secondes de vol devant la
 * fusée (voir {@link GuideTrail}). Elle est verte tant que la fusée est dans le couloir, orange quand elle s'en écarte,
 * rouge au-delà : c'est alors de la vitesse perdue pour l'orbite, et des pointillés montrent par où la rejoindre. La
 * trajectoire vient du serveur (voir {@code FlightPathPayload}) ; elle est la même que suit l'ordinateur de bord quand
 * il pilote.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class FlightCorridor {
    /**
     * Points de trajectoire dessinés devant la fusée (un point tous les 4 ticks : 60 points, douze secondes de vol), et
     * point visé pour suivre le couloir (deux secondes devant).
     */
    private static final int AHEAD = 60;
    private static final int LOOK_AHEAD = 10;

    static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withLocation(Orbitalis.id("pipeline/flight_corridor"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .build();

    private static BlockPos table;
    private static double originX;
    private static double originY;
    private static double originZ;
    private static float[] path;

    private FlightCorridor() {
    }

    @SubscribeEvent
    static void registerPipeline(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(PIPELINE);
    }

    /** La trajectoire idéale du vol arrive du serveur. */
    public static void accept(FlightPathPayload payload) {
        table = payload.table().immutable();
        originX = payload.originX();
        originY = payload.originY();
        originZ = payload.originZ();
        path = payload.path();
    }

    /** La capsule du joueur, si elle monte et qu'il la pilote lui-même, avec sa trajectoire connue ; sinon {@code null}. */
    private static CapsuleEntity piloted() {
        CapsuleEntity capsule = PilotControls.cabin();
        if (capsule == null || !capsule.isFollowingRocket() || !PilotControls.manual() || path == null
                || !table.equals(capsule.getTable())) {
            return null;
        }
        return capsule;
    }

    private static int points() {
        return path.length / 3;
    }

    private static Vec3 point(int k) {
        int i = Mth.clamp(k, 0, points() - 1) * 3;
        return new Vec3(originX + path[i], originY + path[i + 1], originZ + path[i + 2]);
    }

    /** Le point de la trajectoire le plus proche de cet endroit. */
    private static int nearest(Vec3 at) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int k = 0; k < points(); k++) {
            double distance = point(k).distanceToSqr(at);
            if (distance < bestDistance) {
                best = k;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Écart de la capsule à la trajectoire, en blocs. */
    private static double deviation(CapsuleEntity capsule) {
        return point(nearest(capsule.position())).distanceTo(capsule.position());
    }

    /** Le point où regarder pour suivre le couloir : la trajectoire, deux secondes devant la capsule ; {@code null} hors pilotage. */
    static Vec3 lookAhead() {
        CapsuleEntity capsule = piloted();
        return capsule == null ? null : point(nearest(capsule.position()) + LOOK_AHEAD);
    }

    /** Couleur du couloir pour cet écart : vert dedans, orange au bord, rouge au-delà. */
    private static int tint(double deviation) {
        return deviation <= LaunchTableBlockEntity.CORRIDOR * 0.6 ? 0x4FE0A0 : deviation <= LaunchTableBlockEntity.CORRIDOR ? 0xFFC24A : 0xFF5A4A;
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        CapsuleEntity capsule = piloted();
        if (capsule == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        int from = nearest(capsule.position());
        double deviation = deviation(capsule);
        int rgb = tint(deviation);
        java.util.List<Vector3f> path = new java.util.ArrayList<>();
        for (int k = from; k <= Math.min(points() - 1, from + AHEAD); k++) {
            path.add(relative(point(k), camera));
        }
        float time = (minecraft.level.getGameTime() + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20.0F;
        BufferBuilder builder = new BufferBuilder(new ByteBufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 4 * 4096),
                PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean wide = capsule.flightShape() != null && capsule.flightShape().isWide();
        // La traînée naît un peu devant le nez, file sur douze secondes de vol et s'efface au loin.
        GuideTrail.ribbon(builder, GuideTrail.smooth(path, 1.5F),
                new GuideTrail.Style(rgb, wide ? 0.7F : 0.5F, 0.0035F, 36.0F, wide ? 22.0F : 14.0F, 0.55F, 0.85F, 22.0F), time);
        if (deviation > LaunchTableBlockEntity.CORRIDOR * 0.5) {
            // Hors de la ligne : des pointillés partent de la fusée vers le point de la traînée à rejoindre.
            Vec3 nose = capsule.position().add(0.0, capsule.getBbHeight(), 0.0);
            GuideTrail.dashes(builder, relative(nose, camera), relative(point(from + LOOK_AHEAD), camera), rgb, 0.18F, 0.0022F, time,
                    Mth.clamp((float) (deviation / LaunchTableBlockEntity.CORRIDOR), 0.4F, 0.9F));
        }
        draw(minecraft, builder, new Matrix4f(event.getModelViewMatrix()));
    }

    static Vector3f relative(Vec3 at, Vec3 camera) {
        return new Vector3f((float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z));
    }

    static void draw(Minecraft minecraft, BufferBuilder builder, Matrix4f view) {
        try (MeshData data = builder.build()) {
            if (data == null) {
                return;
            }
            int indexCount = data.drawState().indexCount();
            RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
            GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(view);
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            GpuBuffer indexBuffer = indices.getBuffer(indexCount);
            try (GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "Orbitalis flight corridor", GpuBuffer.USAGE_VERTEX, data.vertexBuffer());
                    RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Orbitalis flight corridor",
                            target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(PIPELINE);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", transforms);
                pass.setVertexBuffer(0, vertices.slice());
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(indexCount, 1, 0, 0, 0);
            }
        }
    }

    /**
     * La carte du pilotage, en haut de l'écran. Sans la main : une pastille discrète, la touche pour la prendre. En main :
     * une carte de verre, l'état et la touche pour rendre la main, et la jauge du couloir, qui se remplit avec l'écart
     * (verte, puis orange, rouge au-delà du couloir), avec l'écart en blocs. Elle s'ouvre et se referme en douceur.
     */
    static void drawHud(GuiGraphicsExtractor graphics, Font font, int width, CapsuleEntity capsule) {
        if (capsule == null || !capsule.isFollowingRocket()) {
            return;
        }
        Component key = PilotControls.MANUAL.getTranslatedKeyMessage();
        boolean manual = PilotControls.manual();
        boolean known = manual && path != null && table.equals(capsule.getTable());
        float open = com.orbitalis.client.screen.Ui.tween(com.orbitalis.client.screen.Ui.key(40, 1, 0, 0, 0), known ? 1.0F : 0.0F, 0.0F, 10.0F);
        double deviation = known ? deviation(capsule) : 0.0;
        boolean off = known && deviation > LaunchTableBlockEntity.CORRIDOR;
        int accent = manual ? 0xFF000000 | tint(deviation) : com.orbitalis.client.screen.Ui.MUTED;
        Component line = Component.translatable(!manual ? "pilot.orbitalis.manual.off" : off ? "pilot.orbitalis.manual.off_course" : "pilot.orbitalis.manual.on", key);
        String text = com.orbitalis.client.screen.Ui.fit(font, line.getString(), width - 60);
        int w = Math.max(font.width(text) + 26, Math.round(Mth.lerp(open, 0.0F, 200.0F)));
        w = Math.min(w, width - 20);
        int h = 16 + Math.round(14 * open);
        int x = (width - w) / 2;
        int y = 6;
        com.orbitalis.client.screen.Ui.glass(graphics, x, y, w, h, off ? com.orbitalis.client.screen.Ui.alpha(accent, com.orbitalis.client.screen.Ui.pulse(0.35F, 7.0F)) : accent, 1.0F);
        // La pastille d'état : elle palpite hors du couloir.
        float beat = off ? com.orbitalis.client.screen.Ui.pulse(0.3F, 7.0F) : 1.0F;
        com.orbitalis.client.screen.Ui.dot(graphics, x + 8, y + 5, com.orbitalis.client.screen.Ui.alpha(accent, beat));
        graphics.text(font, text, x + 17, y + 4, manual ? 0xFFEAF6FF : com.orbitalis.client.screen.Ui.MUTED, false);
        if (open < 0.05F) {
            return;
        }
        // La jauge du couloir : de zéro à deux fois sa largeur ; un repère marque le bord du couloir.
        String blocks = Component.translatable("pilot.orbitalis.manual.deviation", Math.round(deviation)).getString();
        int gx = x + 8;
        int gw = w - 24 - font.width(blocks);
        int gy = y + 20;
        if (gw > 30) {
            float share = (float) Mth.clamp(deviation / (2.0 * LaunchTableBlockEntity.CORRIDOR), 0.0, 1.0);
            graphics.fill(gx, gy, gx + Math.round(gw * 0.3F), gy + 4, com.orbitalis.client.screen.Ui.alpha(0xFF4FE0A0, 0.18F * open));
            graphics.fill(gx + Math.round(gw * 0.3F), gy, gx + gw / 2, gy + 4, com.orbitalis.client.screen.Ui.alpha(0xFFFFC24A, 0.18F * open));
            graphics.fill(gx + gw / 2, gy, gx + gw, gy + 4, com.orbitalis.client.screen.Ui.alpha(0xFFFF5A4A, 0.18F * open));
            com.orbitalis.client.screen.Ui.bar(graphics, gx, gy, gw, 4, share, accent);
            graphics.fill(gx + gw / 2, gy - 2, gx + gw / 2 + 1, gy + 6, com.orbitalis.client.screen.Ui.alpha(0xFFFFFFFF, 0.7F * open));
            graphics.text(font, blocks, gx + gw + 8, gy - 2, com.orbitalis.client.screen.Ui.alpha(accent, open), false);
        }
    }
}
