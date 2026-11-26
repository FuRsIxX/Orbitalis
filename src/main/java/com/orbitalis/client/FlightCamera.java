package com.orbitalis.client;

import com.orbitalis.Orbitalis;
import com.orbitalis.phase2.flight.CapsuleEntity;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * La caméra de la montée. Au décollage, la vue passe à l'extérieur de la fusée, pour la voir monter ; tant que le
 * joueur ne touche pas à la souris, elle tourne lentement autour d'elle, un peu au-dessus, comme une caméra de
 * retransmission. Il reprend la main d'un geste ; la vue d'origine revient quand la cabine quitte sa fusée.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class FlightCamera {
    /** Ticks sans geste de la souris avant que la caméra ne tourne d'elle-même. */
    private static final int IDLE_TICKS = 40;
    /** Vitesse de rotation autour de la fusée, en degrés par tick, et inclinaison vers laquelle la vue glisse. */
    private static final float ORBIT_SPEED = 0.18F;
    private static final float ORBIT_PITCH = 8.0F;

    private static boolean ascending;
    private static CameraType before;
    private static float lastYaw;
    private static float lastPitch;
    private static int still;
    /** Ticks passés hors de la capsule pendant le vol, et combien on en attend avant de rendre la vue d'avant. */
    private static int away;
    private static final int AWAY_TICKS = 10;
    /** Ticks sans geste de la souris avant que la vue ne reprenne la poursuite de la fusée pilotée. */
    private static final int CHASE_IDLE = 10;

    private FlightCamera() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        CapsuleEntity capsule = PilotControls.cabin();
        Player player = minecraft.player;
        // De la montée jusqu'à l'amarrage, la vue reste à l'extérieur : le passage dans l'espace se fait sans coupure,
        // et l'on voit la capsule rejoindre la station.
        boolean now = capsule != null && player != null && (capsule.isFollowingRocket() || capsule.getPhase() == CapsuleEntity.Phase.ASCENT
                || capsule.getPhase() == CapsuleEntity.Phase.ORBIT && !capsule.isDocked() && OrbitArrival.arrived());
        if (now && !ascending) {
            before = minecraft.options.getCameraType();
            if (before.isFirstPerson()) {
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            still = 0;
            lastYaw = player.getYRot();
            lastPitch = player.getXRot();
        } else if (!now && ascending && ++away < AWAY_TICKS) {
            // Au passage d'un monde à l'autre, le joueur retrouve sa capsule après quelques ticks : la vue attend.
            return;
        } else if (!now && ascending) {
            if (before != null && minecraft.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
                minecraft.options.setCameraType(before);
            }
            before = null;
        }
        if (now) {
            away = 0;
        }
        ascending = now;
        if (!now || minecraft.isPaused() || minecraft.options.getCameraType().isFirstPerson()) {
            return;
        }
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        net.minecraft.world.phys.Vec3 ahead = FlightCorridor.lookAhead();
        // Un geste de la souris rend la main au joueur ; immobile, la caméra reprend sa ronde.
        if (Math.abs(yaw - lastYaw) > 0.01F || Math.abs(pitch - lastPitch) > 0.01F) {
            still = 0;
        } else if (ahead != null && ++still > CHASE_IDLE) {
            // Le pilote tient la fusée : la vue se place derrière elle et regarde le couloir, deux secondes devant.
            net.minecraft.world.phys.Vec3 look = ahead.subtract(player.getEyePosition());
            float wantedYaw = (float) (Math.toDegrees(Math.atan2(-look.x, look.z)));
            // Le regard ne monte pas trop : la vue reste derrière la fusée, à peu près à sa hauteur, hors de son sillage.
            float wantedPitch = net.minecraft.util.Mth.clamp((float) (-Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)))), -18.0F, 20.0F);
            player.yRotO = yaw;
            player.xRotO = pitch;
            player.setYRot(yaw + net.minecraft.util.Mth.wrapDegrees(wantedYaw - yaw) * 0.12F);
            player.setXRot(pitch + (wantedPitch - pitch) * 0.12F);
        } else if (ahead == null && ++still > IDLE_TICKS) {
            player.yRotO = yaw;
            player.xRotO = pitch;
            player.setYRot(yaw + ORBIT_SPEED);
            player.setXRot(pitch + (ORBIT_PITCH - pitch) * 0.02F);
        }
        lastYaw = player.getYRot();
        lastPitch = player.getXRot();
    }
}
