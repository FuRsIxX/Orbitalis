package com.orbitalis.client;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import com.orbitalis.phase1.spaceport.LaunchTableBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;

/**
 * Le vrai sol vu d'en haut : les relevés lointains des pas de tir (voir {@code LaunchTableBlockEntity.tickFarSurvey}),
 * gardés côté client et peints en images, pour que la Terre qu'on voit sous soi en montant, puis depuis l'orbite, soit
 * la région que l'on survole, et non une planète inventée.
 * <ul>
 * <li><b>La région</b> : 256 × 256 cases de 6 blocs autour du pas de tir. De près, elle prolonge le terrain du monde au-delà
 * de la distance d'affichage.</li>
 * <li><b>La vue d'orbite</b> : 256 × 256 cases de 32 blocs, plus de 8 000 blocs de côté.</li>
 * <li><b>Le pays</b> : 256 × 256 cases de 128 blocs, quelque 2 000 km : la moitié du disque visible depuis l'orbite, aussi fin
 * que la planète qui le prolonge.</li>
 * </ul>
 * Le relief est ombré comme sur la carte (la pente tournée vers le nord-ouest est plus claire), et les bords de chaque
 * relevé s'effacent en douceur dans le sol de la planète.
 */
public final class PlanetSurface {
    /** Rangs des relevés gardés : la région, la vue d'orbite, le pays. */
    static final int REGION = 0;
    static final int ORBIT = 1;
    static final int COUNTRY = 2;
    /** Largeur du fondu au bord d'un relevé, en cases. */
    private static final int FADE = 20;
    /** Distance au-delà de laquelle un pas de tir est trop loin pour que son relevé serve, en blocs. */
    private static final double REACH = 20_000.0;
    /** Nombre de pas de tir dont on garde les relevés. */
    private static final int KEPT = 8;

    private static final Map<BlockPos, Site> SITES = new LinkedHashMap<>(KEPT, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BlockPos, Site> eldest) {
            if (size() > KEPT) {
                eldest.getValue().close();
                return true;
            }
            return false;
        }
    };

    private PlanetSurface() {
    }

    /** Les relevés d'un pas de tir, et leurs images. */
    static final class Site {
        final BlockPos table;
        private final int[][] cells = new int[3][];
        private final DynamicTexture[] textures = new DynamicTexture[3];

        private Site(BlockPos table) {
            this.table = table;
        }

        /** Taille d'une case de ce relevé, en blocs. */
        int step(int slot) {
            return LaunchTableBlockEntity.FAR_STEP[slot == REGION ? 0 : slot == COUNTRY ? 1 : 2];
        }

        /** L'image de ce relevé, peinte au premier besoin ; {@code null} s'il n'est pas encore arrivé. */
        DynamicTexture texture(int slot) {
            if (textures[slot] == null && cells[slot] != null) {
                textures[slot] = paint(cells[slot], slot == REGION ? "region" : slot == COUNTRY ? "country" : "orbit view");
            }
            return textures[slot];
        }

        private void set(int slot, int[] values) {
            cells[slot] = values;
            if (textures[slot] != null) {
                textures[slot].close();
                textures[slot] = null;
            }
        }

        private void close() {
            for (int k = 0; k < textures.length; k++) {
                if (textures[k] != null) {
                    textures[k].close();
                    textures[k] = null;
                }
            }
        }
    }

    /** Un relevé arrive du serveur. On ne garde que la région et la vue d'orbite. */
    public static void accept(BlockPos table, int lod, int[] cells) {
        int size = LaunchTableBlockEntity.FAR_SIZE;
        int slot = lod == 0 ? REGION : lod == 1 ? COUNTRY : lod == LaunchTableBlockEntity.FAR_ORBIT_LOD ? ORBIT : -1;
        if (slot < 0 || cells.length != size * size) {
            return;
        }
        SITES.computeIfAbsent(table.immutable(), Site::new).set(slot, cells);
    }

    /** Le pas de tir le plus proche de ce point, s'il a des relevés et n'est pas trop loin. */
    static Site nearest(double x, double z) {
        Site best = null;
        double bestDistance = REACH * REACH;
        for (Site site : SITES.values()) {
            double dx = site.table.getX() + 0.5 - x;
            double dz = site.table.getZ() + 0.5 - z;
            double distance = dx * dx + dz * dz;
            if (distance < bestDistance && (site.cells[REGION] != null || site.cells[ORBIT] != null || site.cells[COUNTRY] != null)) {
                best = site;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Le relevé de ce pas de tir, s'il est connu. */
    static Site at(BlockPos table) {
        return table == null ? null : SITES.get(table);
    }

    /** Hauteur d'une case au-dessus de la mer, en blocs. */
    private static int height(int cell) {
        return (cell >>> 24) - LaunchTableBlockEntity.MAP_HEIGHT_BIAS;
    }

    /** Peint un relevé : la couleur de chaque case, ombrée par le relief, et un bord qui s'efface. */
    private static DynamicTexture paint(int[] cells, String name) {
        int size = LaunchTableBlockEntity.FAR_SIZE;
        DynamicTexture texture = SkyBodies.texture("ground " + name, size, false);
        NativeImage image = texture.getPixels();
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int cell = cells[z * size + x];
                int rgb = cell & 0xFFFFFF;
                float shade = 1.0F;
                if (!LaunchTableBlockEntity.isFarWater(rgb)) {
                    // Le soleil vient du nord-ouest : une pente qui monte vers lui est sombre, une qui descend, claire.
                    int here = height(cell);
                    int west = x > 0 ? height(cells[z * size + x - 1]) : here;
                    int north = z > 0 ? height(cells[(z - 1) * size + x]) : here;
                    shade = Mth.clamp(1.0F + 0.035F * ((here - west) + (here - north)), 0.72F, 1.22F);
                    // Un léger grain, case par case : une plaine n'est jamais d'une seule teinte vue d'en haut.
                    int hash = (x * 73_856_093) ^ (z * 19_349_663);
                    hash ^= hash >>> 13;
                    shade *= 0.95F + 0.1F * ((hash * 0x5BD1E995 >>> 24) & 0xFF) / 255.0F;
                }
                int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * shade));
                int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * shade));
                int b = Math.min(255, (int) ((rgb & 0xFF) * shade));
                int edge = Math.min(Math.min(x, size - 1 - x), Math.min(z, size - 1 - z));
                float fade = Mth.clamp((edge + 0.5F) / FADE, 0.0F, 1.0F);
                int alpha = (int) (fade * fade * (3.0F - 2.0F * fade) * 255);
                image.setPixel(x, z, alpha << 24 | r << 16 | g << 8 | b);
            }
        }
        texture.upload();
        return texture;
    }
}
