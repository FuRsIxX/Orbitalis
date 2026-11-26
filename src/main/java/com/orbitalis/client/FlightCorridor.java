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
 * montée se dessine dans le ciel, en anneaux lumineux à franchir, une seconde de vol de l'un à l'autre. Ils sont verts
 * tant que la fusée est dans le couloir, orange quand elle s'en écarte, rouges au-delà : c'est alors de la vitesse
 * perdue pour l'orbite. La trajectoire vient du serveur (voir {@code FlightPathPayload}) ; elle est la même que suit
 * l'ordinateur de bord quand il pilote.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class FlightCorridor {
    /** Anneaux dessinés devant la fusée, et points de trajectoire de l'un à l'autre (un point tous les 4 ticks : une seconde). */
    private static final int RINGS = 8;
    private static final int SPACING = 5;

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
        return capsule == null ? null : point(nearest(capsule.position()) + 2 * SPACING);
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
        int rgb = tint(deviation(capsule));
        float radius = capsule.flightShape() != null && capsule.flightShape().isWide() ? 9.0F : 6.0F;
        BufferBuilder builder = new BufferBuilder(new ByteBufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 4 * RINGS * 24),
                PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 1; ring <= RINGS; ring++) {
            int k = from + ring * SPACING;
            if (k >= points() - 1) {
                break;
            }
            Vec3 centre = point(k);
            Vec3 along = point(k + 1).subtract(point(k - 1));
            if (along.lengthSqr() < 1.0E-6) {
                continue;
            }
            // Les anneaux lointains s'estompent ; le plus proche est le plus vif.
            float alpha = 0.9F - 0.08F * (ring - 1);
            ring(builder, centre.subtract(camera), along.normalize(), radius * (1.0F + 0.05F * ring), 0.45F + 0.05F * ring,
                    (int) (alpha * 255) << 24 | rgb);
        }
        draw(minecraft, builder, new Matrix4f(event.getModelViewMatrix()));
    }

    /**
     * Un anneau : seize segments épais, en gros pixels, dans le plan perpendiculaire à la trajectoire, et quatre crans
     * qui marquent son centre.
     */
    private static void ring(BufferBuilder builder, Vec3 centre, Vec3 along, float radius, float thickness, int argb) {
        Vector3f t = new Vector3f((float) along.x, (float) along.y, (float) along.z);
        Vector3f u = new Vector3f(t).cross(Math.abs(t.y) < 0.9F ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(1.0F, 0.0F, 0.0F)).normalize();
        Vector3f v = new Vector3f(t).cross(u).normalize();
        Vector3f c = new Vector3f((float) centre.x, (float) centre.y, (float) centre.z);
        int segments = 16;
        for (int s = 0; s < segments; s++) {
            float a0 = Mth.TWO_PI * s / segments;
            float a1 = Mth.TWO_PI * (s + 1) / segments;
            Vector3f d0 = new Vector3f(u).mul(Mth.cos(a0)).add(new Vector3f(v).mul(Mth.sin(a0)));
            Vector3f d1 = new Vector3f(u).mul(Mth.cos(a1)).add(new Vector3f(v).mul(Mth.sin(a1)));
            float inner = radius - thickness * 0.5F;
            float outer = radius + thickness * 0.5F;
            builder.addVertex(new Vector3f(d0).mul(inner).add(c)).setColor(argb);
            builder.addVertex(new Vector3f(d0).mul(outer).add(c)).setColor(argb);
            builder.addVertex(new Vector3f(d1).mul(outer).add(c)).setColor(argb);
            builder.addVertex(new Vector3f(d1).mul(inner).add(c)).setColor(argb);
        }
        for (int s = 0; s < 4; s++) {
            float angle = Mth.HALF_PI * s;
            Vector3f d = new Vector3f(u).mul(Mth.cos(angle)).add(new Vector3f(v).mul(Mth.sin(angle)));
            Vector3f side = new Vector3f(t).cross(d).normalize(thickness * 0.5F);
            Vector3f in = new Vector3f(d).mul(radius - thickness * 2.5F).add(c);
            Vector3f out = new Vector3f(d).mul(radius).add(c);
            builder.addVertex(new Vector3f(in).sub(side)).setColor(argb);
            builder.addVertex(new Vector3f(out).sub(side)).setColor(argb);
            builder.addVertex(new Vector3f(out).add(side)).setColor(argb);
            builder.addVertex(new Vector3f(in).add(side)).setColor(argb);
        }
    }

    private static void draw(Minecraft minecraft, BufferBuilder builder, Matrix4f view) {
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
     * La ligne du pilotage, en haut de l'écran : en manuel, l'écart au couloir et la touche pour rendre la main à
     * l'ordinateur ; sinon, la touche pour prendre la main.
     */
    static void drawHud(GuiGraphicsExtractor graphics, Font font, int width, CapsuleEntity capsule) {
        if (capsule == null || !capsule.isFollowingRocket()) {
            return;
        }
        Component key = PilotControls.MANUAL.getTranslatedKeyMessage();
        Component line;
        int color;
        if (PilotControls.manual()) {
            if (path == null || !table.equals(capsule.getTable())) {
                line = Component.translatable("pilot.orbitalis.manual.on", key);
                color = 0xFFEAF6FF;
            } else {
                double deviation = deviation(capsule);
                line = Component.translatable(deviation > LaunchTableBlockEntity.CORRIDOR ? "pilot.orbitalis.manual.off_course" : "pilot.orbitalis.manual.on",
                        key).append(Component.literal("  ·  ")).append(Component.translatable("pilot.orbitalis.manual.deviation", Math.round(deviation)));
                color = 0xFF000000 | tint(deviation);
            }
        } else {
            line = Component.translatable("pilot.orbitalis.manual.off", key);
            color = 0xFF7F96A8;
        }
        int textWidth = font.width(line);
        int x = (width - textWidth) / 2;
        graphics.fill(x - 6, 20, x + textWidth + 6, 33, 0xB00C141D);
        graphics.text(font, line, x, 23, color, false);
    }
}
