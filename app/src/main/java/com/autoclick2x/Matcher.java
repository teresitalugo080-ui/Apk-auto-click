package com.autoclick2x;

/** Busca el botón (plantilla circular) en una imagen. Java puro, sin Android. */
public class Matcher {

    public static class Hit {
        public final int x, y, size;
        public final double score;
        Hit(int x, int y, int size, double score) {
            this.x = x; this.y = y; this.size = size; this.score = score;
        }
    }

    private static final int COARSE = 20, FINE = 40;
    private static final double MIN_COARSE = 0.55, MIN_FINE = 0.75;

    private final float[] tpl;
    private final int tplSize;
    private final double tplGold;
    private final Model coarse, fine;
    private int lastSize = 0;

    public Matcher(int[] argb, int size) {
        tplSize = size;
        tpl = gray(argb);
        coarse = new Model(COARSE);
        fine = new Model(FINE);
        tplGold = goldRatio(argb, size, 0, 0, size);
    }

    /** Píxeles dentro del círculo, normalizados (media 0, norma 1). */
    private class Model {
        final int n;
        final int[] dx, dy;
        final float[] val;

        Model(int n) {
            this.n = n;
            float[] img = resize(tpl, tplSize, 0, 0, tplSize, tplSize, n, n);
            double c = (n - 1) / 2.0, r = n / 2.0 * 0.92;
            int count = 0;
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                    if (Math.hypot(x - c, y - c) <= r) count++;
            dx = new int[count];
            dy = new int[count];
            val = new float[count];
            double mean = 0;
            int i = 0;
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                    if (Math.hypot(x - c, y - c) <= r) {
                        dx[i] = x; dy[i] = y; val[i] = img[y * n + x];
                        mean += val[i];
                        i++;
                    }
            mean /= count;
            double norm = 0;
            for (i = 0; i < count; i++) {
                val[i] -= (float) mean;
                norm += val[i] * val[i];
            }
            for (i = 0; i < count; i++) val[i] /= (float) Math.sqrt(norm);
        }

        double score(float[] img, int w, int x, int y) {
            double sum = 0, sq = 0, dot = 0;
            for (int i = 0; i < val.length; i++) {
                float p = img[(y + dy[i]) * w + x + dx[i]];
                sum += p;
                sq += p * p;
                dot += p * val[i];
            }
            double var = sq - sum * sum / val.length;
            return var < 100 ? 0 : dot / Math.sqrt(var);
        }
    }

    public Hit find(int[] argb, int w, int h) {
        float[] img = gray(argb);
        // Primero el último tamaño que funcionó (mucho más rápido).
        if (lastSize > 0) {
            Hit hit = atSize(argb, img, w, h, lastSize);
            if (hit != null) return hit;
        }
        Hit best = null;
        for (double s = 36; s <= Math.min(360, Math.min(w, h)); s *= 1.08) {
            Hit hit = atSize(argb, img, w, h, (int) Math.round(s));
            if (hit != null && (best == null || hit.score > best.score)) best = hit;
        }
        if (best != null) lastSize = best.size;
        return best;
    }

    private Hit atSize(int[] argb, float[] img, int w, int h, int size) {
        if (size > w || size > h) return null;
        double f = (double) COARSE / size;
        int sw = Math.max(COARSE, (int) Math.round(w * f));
        int sh = Math.max(COARSE, (int) Math.round(h * f));
        float[] small = resize(img, w, 0, 0, w, h, sw, sh);
        double top = MIN_COARSE;
        int bx = -1, by = -1;
        for (int y = 0; y + COARSE <= sh; y++)
            for (int x = 0; x + COARSE <= sw; x++) {
                double s = coarse.score(small, sw, x, y);
                if (s > top) { top = s; bx = x; by = y; }
            }
        if (bx < 0) return null;

        // Afinar posición y tamaño alrededor del mejor candidato.
        int px = (int) Math.round(bx / f), py = (int) Math.round(by / f);
        int step = Math.max(1, size / FINE), range = Math.max(2, size / COARSE + 1);
        Hit best = null;
        for (double k = 0.95; k <= 1.051; k += 0.025) {
            int d = (int) Math.round(size * k);
            for (int y = py - range; y <= py + range; y += step)
                for (int x = px - range; x <= px + range; x += step) {
                    if (x < 0 || y < 0 || x + d > w || y + d > h) continue;
                    float[] crop = resize(img, w, x, y, d, d, FINE, FINE);
                    double s = fine.score(crop, FINE, 0, 0);
                    if (s >= MIN_FINE && (best == null || s > best.score))
                        best = new Hit(x, y, d, s);
                }
        }
        if (best == null) return null;
        // Comprobar color: evita confundir formas parecidas de otro color.
        double gold = goldRatio(argb, w, best.x, best.y, best.size);
        return gold >= tplGold * 0.6 ? best : null;
    }

    private static double goldRatio(int[] argb, int w, int x0, int y0, int d) {
        int gold = 0, total = 0;
        double c = (d - 1) / 2.0, r = d / 2.0 * 0.92;
        for (int y = 0; y < d; y++)
            for (int x = 0; x < d; x++) {
                if (Math.hypot(x - c, y - c) > r) continue;
                int p = argb[(y0 + y) * w + x0 + x];
                int red = (p >> 16) & 255, green = (p >> 8) & 255, blue = p & 255;
                total++;
                if (red > 150 && green > 100 && red - blue > 50 && green > blue) gold++;
            }
        return total == 0 ? 0 : (double) gold / total;
    }

    private static float[] gray(int[] argb) {
        float[] g = new float[argb.length];
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            g[i] = 0.299f * ((p >> 16) & 255) + 0.587f * ((p >> 8) & 255) + 0.114f * (p & 255);
        }
        return g;
    }

    /** Reescala un recorte promediando los píxeles de cada celda. */
    private static float[] resize(float[] src, int stride, int x0, int y0, int w, int h, int nw, int nh) {
        float[] out = new float[nw * nh];
        for (int y = 0; y < nh; y++) {
            int ya = y * h / nh, yb = Math.max(ya + 1, (y + 1) * h / nh);
            for (int x = 0; x < nw; x++) {
                int xa = x * w / nw, xb = Math.max(xa + 1, (x + 1) * w / nw);
                float sum = 0;
                for (int j = ya; j < yb; j++)
                    for (int i = xa; i < xb; i++) sum += src[(y0 + j) * stride + x0 + i];
                out[y * nw + x] = sum / ((yb - ya) * (xb - xa));
            }
        }
        return out;
    }
}
