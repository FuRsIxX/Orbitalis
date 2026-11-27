package com.orbitalis.client.screen;

import java.util.Map;
import java.util.WeakHashMap;

import com.orbitalis.Orbitalis;

import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * L'ouverture des écrans d'Orbitalis : quand on en ouvre un depuis le jeu, il monte de quelques pixels en grandissant à
 * peine, et sort d'un voile sombre, en un cinquième de seconde. D'un écran du mod à l'autre, rien ne bouge : on navigue
 * sans attendre. Aucun écran n'a rien à faire pour cela.
 * <p>
 * Un écran de taille fixe ({@link Ui.Sized}) qui ne tient pas dans la fenêtre à l'échelle d'interface choisie (une
 * fenêtre basse, un grand écran en échelle automatique) fait descendre l'échelle d'un cran, ou de plus s'il le faut,
 * le temps qu'il est ouvert : il tient alors en entier, son texte reste net, et la souris tombe juste. L'échelle
 * revient à sa fermeture.
 */
@EventBusSubscriber(modid = Orbitalis.MODID, value = Dist.CLIENT)
public final class UiMotion {
    /** Durée de l'ouverture, en secondes. */
    private static final float OPEN_SECONDS = 0.2F;

    private static final Map<Screen, Long> OPENED = new WeakHashMap<>();
    private static Screen transformed;
    private static float shown;

    private UiMotion() {
    }

    /** Vrai pour un écran du mod (hors outils de développement et écran de chargement). */
    static boolean ours(Screen screen) {
        String name = screen.getClass().getName();
        return name.startsWith("com.orbitalis.client.") && !name.startsWith("com.orbitalis.client.dev.") && !(screen instanceof LevelLoadingScreen);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onOpening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        if (!event.isCanceled() && screen != shrunkFor) {
            // L'écran qui avait réduit l'échelle s'en va : elle revient avant que le suivant se mette en page.
            restore();
        }
        if (event.isCanceled() || screen == null || !ours(screen)) {
            return;
        }
        Screen current = event.getCurrentScreen();
        if (current == null || !ours(current)) {
            OPENED.put(screen, System.nanoTime());
        }
    }

    /** L'écran du mod qui a fait descendre l'échelle d'interface, tant qu'il est ouvert. */
    private static Screen shrunkFor;
    private static boolean fitting;
    private static boolean restoring;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onInit(ScreenEvent.Init.Post event) {
        // Pendant un retour à l'échelle normale, l'écran qui s'en va se remet en page : on ne le réduit pas de nouveau.
        if (fitting || restoring || !(event.getScreen() instanceof Ui.Sized sized)) {
            return;
        }
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        int scale = window.getGuiScale();
        int fitted = scale;
        while (fitted > 1 && (window.getWidth() / fitted < sized.designWidth() + 4 || window.getHeight() / fitted < sized.designHeight() + 4)) {
            fitted--;
        }
        if (fitted == scale) {
            return;
        }
        fitting = true;
        try {
            window.setGuiScale(fitted);
            shrunkFor = event.getScreen();
            event.getScreen().resize(window.getGuiScaledWidth(), window.getGuiScaledHeight());
        } finally {
            fitting = false;
        }
    }

    @SubscribeEvent
    static void onClosing(ScreenEvent.Closing event) {
        if (event.getScreen() == shrunkFor) {
            restore();
        }
    }

    /** Filet de sécurité : l'écran n'est plus affiché (fermé sans prévenir, remplacé) ; l'échelle revient. */
    @SubscribeEvent
    static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (shrunkFor != null && net.minecraft.client.Minecraft.getInstance().gui.screen() != shrunkFor) {
            restore();
        }
    }

    /** Rend à l'interface l'échelle choisie dans les options. */
    private static void restore() {
        if (shrunkFor != null) {
            shrunkFor = null;
            restoring = true;
            try {
                net.minecraft.client.Minecraft.getInstance().resizeGui();
            } finally {
                restoring = false;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPre(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        Long at = OPENED.get(screen);
        transformed = null;
        if (at == null || event.isCanceled()) {
            return;
        }
        float t = (System.nanoTime() - at) / 1.0E9F / OPEN_SECONDS;
        if (t >= 1.0F) {
            OPENED.remove(screen);
            return;
        }
        shown = Ui.easeOut(t);
        float cx = screen.width * 0.5F;
        float cy = screen.height * 0.5F;
        float scale = 0.965F + 0.035F * shown;
        var pose = event.getGuiGraphics().pose();
        pose.pushMatrix();
        pose.translate(cx, cy + 6.0F * (1.0F - shown));
        pose.scale(scale, scale);
        pose.translate(-cx, -cy);
        transformed = screen;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPost(ScreenEvent.Render.Post event) {
        if (transformed == null || transformed != event.getScreen()) {
            return;
        }
        transformed = null;
        event.getGuiGraphics().pose().popMatrix();
        event.getGuiGraphics().fill(0, 0, event.getScreen().width, event.getScreen().height, Ui.alpha(0xFF07090C, 0.85F * (1.0F - shown)));
    }
}
