package com.orbitalis.client;

import com.orbitalis.Orbitalis;
import com.orbitalis.phase2.survival.SpaceRules;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;

/**
 * L'écran du changement de monde, à l'arrivée dans une orbite. Pendant un saut en distorsion, le joueur ne doit pas voir
 * « Chargement du terrain » : l'écran ne dessine rien, et l'on voit à travers le tunnel et l'onde de choc (voir
 * {@link WarpFx}) le temps que le monde d'arrivée se charge. Hors d'un saut, c'est l'écran ordinaire du jeu.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public class WarpLoadingScreen extends LevelLoadingScreen {
    public WarpLoadingScreen(LevelLoadTracker tracker, LevelLoadingScreen.Reason reason) {
        super(tracker, reason);
    }

    @SubscribeEvent
    static void register(RegisterDimensionTransitionScreenEvent event) {
        for (var orbit : java.util.List.of(SpaceRules.ORBIT, SpaceRules.PROXIMA_ORBIT, SpaceRules.TRAPPIST_ORBIT, SpaceRules.KEPLER_ORBIT,
                SpaceRules.TARANTULA_ORBIT)) {
            event.registerIncomingEffect(orbit, WarpLoadingScreen::new);
        }
        // Le retour d'orbite sur Terre, sans coupure (voir EarthReturn).
        event.registerIncomingEffect(net.minecraft.world.level.Level.OVERWORLD, WarpLoadingScreen::new);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Pendant un saut, ou à l'arrivée d'une montée sans coupure (voir OrbitArrival), on voit à travers.
        if (!WarpFx.active() && !(OrbitArrival.hidingLoad() || EarthReturn.hidingLoad())) {
            super.extractBackground(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if ((OrbitArrival.hidingLoad() || EarthReturn.hidingLoad()) && !WarpFx.active()) {
            // Arrivée d'une montée : rien à dessiner, le ciel de l'orbite reprend l'image du ciel d'en haut.
            return;
        }
        if (!WarpFx.active()) {
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            return;
        }
        // L'interface du jeu est cachée tant que cet écran est ouvert : l'éclair du départ se dessine ici.
        float flash = WarpFx.flashNow();
        if (flash > 0.004F) {
            graphics.fill(0, 0, width, height, (int) (flash * 240) << 24 | WarpFx.glow());
        }
    }
}
