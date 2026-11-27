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
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * L'amarrage, vu de la capsule : l'axe du sas de la station, tracé d'une traînée de lumière qui file jusqu'à lui (voir
 * {@link GuideTrail}), et la cible du sas. Elles sont vertes quand la capsule est bien dans l'axe, orange à côté, rouges
 * loin de lui ; hors de l'axe, des pointillés montrent où le rejoindre. La cible passe au rouge si l'on arrive trop vite
 * pour que les verrous prennent. En haut de l'écran, la distance au sas, la vitesse et le décalage, et la touche qui
 * prend (ou rend) la main. L'ordinateur, lui, amarre seul (voir {@code CapsuleEntity.tickApproach}).
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class DockingGuide {
    /** Longueur de l'axe tracé devant le sas, en blocs. */
    private static final float LENGTH = 60.0F;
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
        BufferBuilder builder = new BufferBuilder(new ByteBufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 4 * 2048),
                PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float time = (minecraft.level.getGameTime() + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20.0F;
        // L'axe du sas, du large jusqu'à lui : la lumière file vers le sas.
        java.util.List<org.joml.Vector3f> path = new java.util.ArrayList<>();
        for (float z = LENGTH; z >= 0.0F; z -= 1.5F) {
            path.add(FlightCorridor.relative(dock.add(0.0, 0.0, z), camera));
        }
        path.add(FlightCorridor.relative(dock, camera));
        GuideTrail.ribbon(builder, path, new GuideTrail.Style(rgb, 0.06F, 0.0025F, 4.0F, 20.0F, 1.0F, 0.8F, 6.0F), time);
        if (offset > ALIGNED) {
            // Hors de l'axe : des pointillés de la capsule jusqu'à lui, à sa hauteur.
            double along = Math.max(0.0, capsule.getZ() - dock.z);
            GuideTrail.dashes(builder, FlightCorridor.relative(capsule.position(), camera), FlightCorridor.relative(dock.add(0.0, 0.0, along), camera),
                    rgb, 0.04F, 0.0018F, time, 0.8F);
        }
        // La cible du sas : rouge si la capsule arrive trop vite pour que les verrous prennent.
        boolean tooFast = speed(capsule) > CapsuleEntity.CONTACT_SPEED && capsule.position().distanceTo(dock) < 12.0;
        GuideTrail.target(builder, FlightCorridor.relative(dock, camera), new org.joml.Vector3f(0.0F, 0.0F, 1.0F), 0.95F, 0.1F,
                0xE6000000 | (tooFast ? 0xFF5A4A : rgb), 0.5F + 0.5F * Mth.sin(time * (tooFast ? 12.0F : 4.0F)));
        FlightCorridor.draw(minecraft, builder, new Matrix4f(event.getModelViewMatrix()));
    }

    /**
     * La carte de l'amarrage, en haut de l'écran. Sans la main : une pastille, la touche pour la prendre. En main : une
     * carte de verre avec l'état, la distance, la vitesse et le décalage, et à droite un petit viseur : la croix est
     * l'axe du sas, le point la capsule ; il doit rester au centre. La vitesse passe au rouge quand elle est trop
     * grande pour que les verrous prennent.
     */
    @SubscribeEvent
    static void onGui(RenderGuiEvent.Post event) {
        CapsuleEntity capsule = approaching();
        Minecraft minecraft = Minecraft.getInstance();
        if (capsule == null || minecraft.gui.screen() != null) {
            return;
        }
        Font font = minecraft.font;
        var graphics = event.getGuiGraphics();
        Component key = PilotControls.MANUAL.getTranslatedKeyMessage();
        boolean manual = PilotControls.manual();
        float open = com.orbitalis.client.screen.Ui.tween(com.orbitalis.client.screen.Ui.key(41, 1, 0, 0, 0), manual ? 1.0F : 0.0F, 0.0F, 10.0F);
        int width = minecraft.getWindow().getGuiScaledWidth();
        Vec3 dock = dockPoint(capsule);
        double distance = capsule.position().distanceTo(dock);
        double offset = offset(capsule, dock);
        boolean tooFast = speed(capsule) > CapsuleEntity.CONTACT_SPEED && distance < 12.0;
        int accent = manual ? 0xFF000000 | (tooFast ? 0xFF5A4A : tint(offset)) : com.orbitalis.client.screen.Ui.MUTED;
        String title = com.orbitalis.client.screen.Ui.fit(font, Component.translatable(manual ? "pilot.orbitalis.dock.on" : "pilot.orbitalis.dock.off", key)
                .getString(), width - 80);
        String status = Component.translatable("pilot.orbitalis.dock.status", String.format(Locale.ROOT, "%.1f", distance),
                String.format(Locale.ROOT, "%.1f", speed(capsule) * 20.0), String.format(Locale.ROOT, "%.1f", offset)).getString();
        int sight = 22;
        int textW = Math.max(font.width(title), manual ? font.width(status) : 0);
        int w = Math.min(width - 20, textW + 26 + Math.round((sight + 8) * open));
        int h = 16 + Math.round(14 * open);
        int x = (width - w) / 2;
        int y = 6;
        com.orbitalis.client.screen.Ui.glass(graphics, x, y, w, h, accent, 1.0F);
        com.orbitalis.client.screen.Ui.dot(graphics, x + 8, y + 5, accent);
        graphics.text(font, title, x + 17, y + 4, manual ? 0xFFEAF6FF : com.orbitalis.client.screen.Ui.MUTED, false);
        if (open < 0.05F) {
            return;
        }
        graphics.text(font, com.orbitalis.client.screen.Ui.fit(font, status, w - 30 - sight), x + 17, y + 17,
                com.orbitalis.client.screen.Ui.alpha(tooFast ? 0xFFFF5A4A : 0xFFB8C4D0, open), false);
        // Le viseur : l'axe du sas au centre, la capsule en point (à deux blocs du centre, elle touche le bord).
        int sx = x + w - sight - 6;
        int sy = y + 3;
        int sh = Math.min(sight, h - 6);
        graphics.fill(sx, sy, sx + sight, sy + sh, com.orbitalis.client.screen.Ui.alpha(0xFF05080C, 0.7F * open));
        graphics.fill(sx + sight / 2, sy + 1, sx + sight / 2 + 1, sy + sh - 1, com.orbitalis.client.screen.Ui.alpha(0xFFFFFFFF, 0.25F * open));
        graphics.fill(sx + 1, sy + sh / 2, sx + sight - 1, sy + sh / 2 + 1, com.orbitalis.client.screen.Ui.alpha(0xFFFFFFFF, 0.25F * open));
        float dx = (float) Mth.clamp((capsule.getX() - dock.x) / 2.0, -1.0, 1.0);
        float dy = (float) Mth.clamp((dock.y - capsule.getY()) / 2.0, -1.0, 1.0);
        int px = sx + sight / 2 + Math.round(dx * (sight / 2 - 3)) - 1;
        int py = sy + sh / 2 + Math.round(dy * (sh / 2 - 3)) - 1;
        graphics.fill(px, py, px + 3, py + 3, com.orbitalis.client.screen.Ui.alpha(accent, open));
    }
}
