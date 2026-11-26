package com.orbitalis.client;

import java.util.Locale;

import org.joml.Matrix4f;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.orbitalis.Orbitalis;
import com.orbitalis.phase2.flight.CapsuleEntity;
import com.orbitalis.phase2.station.StationManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * L'amarrage, vu de la capsule : l'axe du sas de la station, jalonné d'anneaux jusqu'à lui, et la cible du sas. Ils sont
 * verts quand la capsule est bien dans l'axe, orange à côté, rouges loin de lui ; la cible passe au rouge si l'on arrive
 * trop vite pour que les verrous prennent. En haut de l'écran, la distance au sas, la vitesse et le décalage, et la
 * touche qui prend (ou rend) la main. L'ordinateur, lui, amarre seul (voir {@code CapsuleEntity.tickApproach}).
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class DockingGuide {
    /** Anneaux posés sur l'axe du sas, et leur espacement, en blocs. */
    private static final int MARKS = 10;
    private static final float SPACING = 6.0F;
    /** Décalage à l'axe sous lequel la capsule est « dans l'axe », en blocs. */
    private static final double ALIGNED = 0.35;

    private DockingGuide() {
    }

    /** La capsule du joueur, si elle approche d'une station ; sinon {@code null}. */
    private static CapsuleEntity approaching() {
        CapsuleEntity capsule = PilotControls.cabin();
        return capsule != null && capsule.approaching() != null ? capsule : null;
    }

    /** Le point où la capsule s'amarre, devant le sas de la station qu'elle rejoint. */
    static Vec3 dockPoint(CapsuleEntity capsule) {
        BlockPos station = capsule.approaching();
        return station == null ? null : StationManager.capsulePositionAt(station);
    }

    /** Décalage de la capsule à l'axe du sas (qui part du sas vers +z), en blocs. */
    private static double offset(CapsuleEntity capsule, Vec3 dock) {
        return Math.hypot(capsule.getX() - dock.x, capsule.getY() - dock.y);
    }

    /** Vitesse de la capsule, en blocs par tick. */
    private static double speed(CapsuleEntity capsule) {
        return capsule.position().subtract(capsule.xo, capsule.yo, capsule.zo).length();
    }

    private static int tint(double offset) {
        return offset <= ALIGNED ? 0x4FE0A0 : offset <= 1.5 ? 0xFFC24A : 0xFF5A4A;
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        CapsuleEntity capsule = approaching();
        if (capsule == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        Vec3 dock = dockPoint(capsule);
        double offset = offset(capsule, dock);
        int rgb = tint(offset);
        Vec3 axis = new Vec3(0.0, 0.0, 1.0);
        BufferBuilder builder = new BufferBuilder(new ByteBufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 4 * (MARKS + 1) * 24),
                PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int mark = 1; mark <= MARKS; mark++) {
            float alpha = 0.75F - 0.05F * mark;
            FlightCorridor.ring(builder, dock.add(axis.scale(mark * SPACING)).subtract(camera), axis, 1.2F + 0.12F * mark, 0.12F,
                    (int) (alpha * 255) << 24 | rgb);
        }
        // La cible du sas : rouge si la capsule arrive trop vite pour que les verrous prennent.
        boolean tooFast = speed(capsule) > CapsuleEntity.CONTACT_SPEED && capsule.position().distanceTo(dock) < 12.0;
        FlightCorridor.ring(builder, dock.subtract(camera), axis, 0.9F, 0.16F, 0xE6000000 | (tooFast ? 0xFF5A4A : rgb));
        FlightCorridor.draw(minecraft, builder, new Matrix4f(event.getModelViewMatrix()));
    }

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Post event) {
        CapsuleEntity capsule = approaching();
        Minecraft minecraft = Minecraft.getInstance();
        if (capsule == null) {
            return;
        }
        Font font = minecraft.font;
        Component key = PilotControls.MANUAL.getTranslatedKeyMessage();
        Component line;
        int color;
        if (PilotControls.manual()) {
            Vec3 dock = dockPoint(capsule);
            double distance = capsule.position().distanceTo(dock);
            double offset = offset(capsule, dock);
            line = Component.translatable("pilot.orbitalis.dock.on", key).append(Component.literal("  ·  "))
                    .append(Component.translatable("pilot.orbitalis.dock.status", String.format(Locale.ROOT, "%.1f", distance),
                            String.format(Locale.ROOT, "%.1f", speed(capsule) * 20.0), String.format(Locale.ROOT, "%.1f", offset)));
            color = 0xFF000000 | tint(offset);
        } else {
            line = Component.translatable("pilot.orbitalis.dock.off", key);
            color = 0xFF7F96A8;
        }
        int width = minecraft.getWindow().getGuiScaledWidth();
        int textWidth = font.width(line);
        int x = (width - textWidth) / 2;
        event.getGuiGraphics().fill(x - 6, 20, x + textWidth + 6, 33, 0xB00C141D);
        event.getGuiGraphics().text(font, line, x, 23, color, false);
    }
}
