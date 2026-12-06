package ua.talos.assets.internal.service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

/**
 * Pure-Java headless procedural 256x256 PNG generator for starter camouflage albedo textures,
 * FLIR thermal heat masks, and matte-gray model preview thumbnails.
 */
public final class ProceduralTextureGenerator {

    private static final int SIZE = 256;

    private ProceduralTextureGenerator() {
    }

    public static byte[] generateMm14PixelCamoPng() {
        int[] palette = {
                0x5D664F, // MM-14 olive base
                0x8C8F73, // light khaki
                0x6E7566, // sage gray
                0x3F4637  // dark forest shadow
        };
        return generatePixelCamo(palette, 8, 1001L);
    }

    public static byte[] generateOliveFieldPng() {
        return generateMatteSurface(0x4B563C, 7, true, 2002L);
    }

    public static byte[] generateWinterCamoPng() {
        int[] palette = {
                0xCFD3D6, // matte snow gray-white
                0xDCE0E3, // bright snow
                0xB4BBC0, // cool shadow
                0x6D756E  // muted winter twig
        };
        return generateBlotchCamo(palette, 3003L, 0.72);
    }

    public static byte[] generateCivilianWhitePng() {
        return generateMatteSurface(0xD8DCE0, 4, false, 4004L);
    }

    public static byte[] generateHostileDarkGreenPng() {
        int[] palette = {
                0x384539, // dark forest green
                0x2B362C, // deep pine
                0x495443, // marsh olive
                0x212923  // dark charcoal-green
        };
        return generateBlotchCamo(palette, 5005L, 0.50);
    }

    /**
     * Generates a 256x256 grayscale FLIR thermal mask PNG (brighter pixels = hotter surface in FLIR shader).
     */
    public static byte[] generateThermalMaskPng(double baseHeat, double hotSpotHeat, long seed) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Random rnd = new Random(seed);
        int base = clampByte((int) Math.round(baseHeat * 255.0));
        int hot = clampByte((int) Math.round(hotSpotHeat * 255.0));

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = (x - SIZE * 0.5) / (SIZE * 0.35);
                double dy = (y - SIZE * 0.55) / (SIZE * 0.30);
                double radial = Math.exp(-(dx * dx + dy * dy) * 1.4);
                int noise = rnd.nextInt(13) - 6;
                int v = clampByte((int) Math.round(base + (hot - base) * radial) + noise);
                // Slight panel seam cooling lines
                if (x % 64 == 0 || y % 64 == 0) {
                    v = clampByte(v - 18);
                }
                img.setRGB(x, y, (v << 16) | (v << 8) | v);
            }
        }
        return encodePng(img);
    }

    /**
     * Generates a clean, minimal matte-gray schematic thumbnail PNG for a starter model.
     */
    public static byte[] generateStarterThumbnailPng(boolean isTank) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        // Matte dark-gray background (#23262A) with subtle grid
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int bg = (x % 32 == 0 || y % 32 == 0) ? 0x2B2F34 : 0x222529;
                img.setRGB(x, y, bg);
            }
        }
        if (isTank) {
            // Hull & tracks silhouette
            fillRect(img, 54, 146, 148, 34, 0x3A3F45); // tracks
            fillRect(img, 62, 124, 132, 26, 0x5D664F); // hull
            fillRect(img, 88, 94, 74, 30, 0x6B745C);   // turret
            fillRect(img, 162, 104, 62, 8, 0x7A836B);  // barrel
            fillRect(img, 140, 84, 14, 10, 0x3D434A);  // optics
        } else {
            // Quadcopter silhouette
            fillRect(img, 96, 118, 64, 22, 0xB6BCC2);  // central body
            fillRect(img, 52, 126, 152, 6, 0x565C64);  // booms
            fillRect(img, 36, 112, 48, 5, 0x8F969E);   // left rotor
            fillRect(img, 172, 112, 48, 5, 0x8F969E);  // right rotor
            fillRect(img, 116, 140, 24, 16, 0x3C4148); // gimbal
        }
        return encodePng(img);
    }

    private static byte[] generatePixelCamo(int[] palette, int blockSize, long seed) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Random rnd = new Random(seed);
        int grid = SIZE / blockSize;
        int[][] cells = new int[grid][grid];
        // Seed weighted digital blocks
        for (int gy = 0; gy < grid; gy++) {
            for (int gx = 0; gx < grid; gx++) {
                double r = rnd.nextDouble();
                int idx = r < 0.42 ? 0 : (r < 0.68 ? 1 : (r < 0.86 ? 2 : 3));
                cells[gy][gx] = idx;
            }
        }
        // Horizontal elongation pass typical of MM-14 pixel camo
        for (int gy = 0; gy < grid; gy++) {
            for (int gx = 1; gx < grid; gx++) {
                if (rnd.nextDouble() < 0.45) {
                    cells[gy][gx] = cells[gy][gx - 1];
                }
            }
        }
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int baseRgb = palette[cells[y / blockSize][x / blockSize]];
                int grain = rnd.nextInt(9) - 4;
                img.setRGB(x, y, shiftRgb(baseRgb, grain));
            }
        }
        return encodePng(img);
    }

    private static byte[] generateBlotchCamo(int[] palette, long seed, double primaryWeight) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Random rnd = new Random(seed);
        int[] cx = new int[28];
        int[] cy = new int[28];
        int[] rx = new int[28];
        int[] ry = new int[28];
        int[] col = new int[28];
        for (int i = 0; i < cx.length; i++) {
            cx[i] = rnd.nextInt(SIZE);
            cy[i] = rnd.nextInt(SIZE);
            rx[i] = 20 + rnd.nextInt(46);
            ry[i] = 16 + rnd.nextInt(38);
            double p = rnd.nextDouble();
            col[i] = p < primaryWeight ? palette[1] : (p < primaryWeight + 0.20 ? palette[2] : palette[3]);
        }

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int rgb = palette[0];
                for (int i = 0; i < cx.length; i++) {
                    double dx = (x - cx[i]) / (double) rx[i];
                    double dy = (y - cy[i]) / (double) ry[i];
                    if (dx * dx + dy * dy <= 1.0) {
                        rgb = col[i];
                    }
                }
                int grain = rnd.nextInt(9) - 4;
                img.setRGB(x, y, shiftRgb(rgb, grain));
            }
        }
        return encodePng(img);
    }

    private static byte[] generateMatteSurface(int baseRgb, int grainSpread, boolean withPanelSeams, long seed) {
        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Random rnd = new Random(seed);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int delta = rnd.nextInt(grainSpread * 2 + 1) - grainSpread;
                if (withPanelSeams && (x == 128 || y == 128 || x == 0 || y == 0)) {
                    delta -= 14;
                }
                img.setRGB(x, y, shiftRgb(baseRgb, delta));
            }
        }
        return encodePng(img);
    }

    private static void fillRect(BufferedImage img, int x0, int y0, int w, int h, int rgb) {
        int x1 = Math.min(SIZE, x0 + w);
        int y1 = Math.min(SIZE, y0 + h);
        for (int y = Math.max(0, y0); y < y1; y++) {
            for (int x = Math.max(0, x0); x < x1; x++) {
                img.setRGB(x, y, rgb);
            }
        }
    }

    private static int shiftRgb(int rgb, int delta) {
        int r = clampByte(((rgb >> 16) & 0xFF) + delta);
        int g = clampByte(((rgb >> 8) & 0xFF) + delta);
        int b = clampByte((rgb & 0xFF) + delta);
        return (r << 16) | (g << 8) | b;
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static byte[] encodePng(BufferedImage img) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode procedural PNG texture", ex);
        }
    }
}
