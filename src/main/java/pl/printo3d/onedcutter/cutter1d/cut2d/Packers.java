package pl.printo3d.onedcutter.cutter1d.cut2d;

import java.util.ArrayList;
import java.util.List;

/**
 * Pakowanie jednej płyty. Wszystko w całkowitych jednostkach "napompowanych" o rzaz: element zajmuje
 * (dł + rzaz) × (szer + rzaz), pole płyty to (L_użyteczne + rzaz) × (W_użyteczne + rzaz). Dzięki temu
 * sąsiednie elementy są zawsze rozdzielone dokładnie rzazem, a przy krawędzi płyty rzaz "wychodzi" poza nią.
 */
final class Packers {

    private Packers() {
    }

    record Item(int id, int part, int w, int h, boolean canRotate) {
        long area() {
            return (long) w * h;
        }
    }

    record Placed(Item item, int x, int y, int w, int h, boolean rotated) {
    }

    /** biggestFree = największy wolny prostokąt, czyli resztka w jednym kawałku. */
    record Packing(List<Placed> placed, long area, long biggestFree) {
    }

    record Rect(int x, int y, int w, int h) {
        long area() {
            return (long) w * h;
        }
    }

    enum Fit { BEST_AREA, BEST_SHORT_SIDE, BEST_LONG_SIDE, BOTTOM_LEFT }

    enum Split { HORIZONTAL, VERTICAL, SHORTER_LEFTOVER, LONGER_LEFTOVER, MIN_AREA, MAX_AREA }

    // ------------------------------------------------------------------ gilotyna

    /**
     * Packer gilotynowy (Jylänki): wolne prostokąty dzielone wyłącznie cięciem przez cały prostokąt, bez
     * scalania — każde ułożenie da się wyciąć piłą formatową. HORIZONTAL = najpierw pasy wzdłuż osi X.
     */
    static Packing guillotine(List<Item> order, int binW, int binH, Fit fit, Split split) {
        List<Rect> free = new ArrayList<>();
        free.add(new Rect(0, 0, binW, binH));
        List<Placed> placed = new ArrayList<>();
        long area = 0;
        for (Item it : order) {
            int bestIdx = -1;
            boolean bestRot = false;
            long bestScore = Long.MAX_VALUE;
            long bestScore2 = Long.MAX_VALUE;
            for (int i = 0; i < free.size(); i++) {
                Rect f = free.get(i);
                for (int r = 0; r < (it.canRotate() && it.w() != it.h() ? 2 : 1); r++) {
                    int w = r == 0 ? it.w() : it.h();
                    int h = r == 0 ? it.h() : it.w();
                    if (w > f.w() || h > f.h()) {
                        continue;
                    }
                    long[] s = score(fit, f, w, h);
                    if (s[0] < bestScore || (s[0] == bestScore && s[1] < bestScore2)) {
                        bestScore = s[0];
                        bestScore2 = s[1];
                        bestIdx = i;
                        bestRot = r == 1;
                    }
                }
            }
            if (bestIdx < 0) {
                continue;
            }
            Rect f = free.remove(bestIdx);
            int w = bestRot ? it.h() : it.w();
            int h = bestRot ? it.w() : it.h();
            placed.add(new Placed(it, f.x(), f.y(), w, h, bestRot));
            area += (long) w * h;

            int wr = f.w() - w;
            int hr = f.h() - h;
            boolean horizontal = switch (split) {
                case HORIZONTAL -> true;
                case VERTICAL -> false;
                case SHORTER_LEFTOVER -> wr <= hr;
                case LONGER_LEFTOVER -> wr > hr;
                case MIN_AREA -> (long) w * hr > (long) wr * h;
                case MAX_AREA -> (long) w * hr <= (long) wr * h;
            };
            Rect a;
            Rect b;
            if (horizontal) { // cięcie poziome na y+h przez całą szerokość wolnego prostokąta
                a = new Rect(f.x() + w, f.y(), wr, h);
                b = new Rect(f.x(), f.y() + h, f.w(), hr);
            } else { // cięcie pionowe na x+w przez całą wysokość
                a = new Rect(f.x() + w, f.y(), wr, f.h());
                b = new Rect(f.x(), f.y() + h, w, hr);
            }
            if (a.w() > 0 && a.h() > 0) {
                free.add(a);
            }
            if (b.w() > 0 && b.h() > 0) {
                free.add(b);
            }
        }
        return new Packing(placed, area, biggest(free));
    }

    private static long biggest(List<Rect> free) {
        return free.stream().mapToLong(Rect::area).max().orElse(0);
    }

    private static long[] score(Fit fit, Rect f, int w, int h) {
        long dw = f.w() - w;
        long dh = f.h() - h;
        return switch (fit) {
            case BEST_AREA -> new long[] { f.area() - (long) w * h, Math.min(dw, dh) };
            case BEST_SHORT_SIDE -> new long[] { Math.min(dw, dh), Math.max(dw, dh) };
            case BEST_LONG_SIDE -> new long[] { Math.max(dw, dh), Math.min(dw, dh) };
            case BOTTOM_LEFT -> new long[] { f.y() + (long) h, f.x() };
        };
    }

    // ------------------------------------------------------------------ MaxRects

    /** MaxRects (cięcie swobodne / CNC) — gęstsze ułożenia, ale nie zawsze wykonalne piłą formatową. */
    static Packing maxRects(List<Item> order, int binW, int binH, Fit fit) {
        List<Rect> free = new ArrayList<>();
        free.add(new Rect(0, 0, binW, binH));
        List<Placed> placed = new ArrayList<>();
        long area = 0;
        for (Item it : order) {
            Rect best = null;
            boolean bestRot = false;
            long bestScore = Long.MAX_VALUE;
            long bestScore2 = Long.MAX_VALUE;
            for (Rect f : free) {
                for (int r = 0; r < (it.canRotate() && it.w() != it.h() ? 2 : 1); r++) {
                    int w = r == 0 ? it.w() : it.h();
                    int h = r == 0 ? it.h() : it.w();
                    if (w > f.w() || h > f.h()) {
                        continue;
                    }
                    long[] s = score(fit, f, w, h);
                    if (s[0] < bestScore || (s[0] == bestScore && s[1] < bestScore2)) {
                        bestScore = s[0];
                        bestScore2 = s[1];
                        best = new Rect(f.x(), f.y(), w, h);
                        bestRot = r == 1;
                    }
                }
            }
            if (best == null) {
                continue;
            }
            placed.add(new Placed(it, best.x(), best.y(), best.w(), best.h(), bestRot));
            area += best.area();

            List<Rect> next = new ArrayList<>();
            for (Rect f : free) {
                if (!intersects(f, best)) {
                    next.add(f);
                    continue;
                }
                if (best.x() > f.x()) {
                    next.add(new Rect(f.x(), f.y(), best.x() - f.x(), f.h()));
                }
                if (best.x() + best.w() < f.x() + f.w()) {
                    next.add(new Rect(best.x() + best.w(), f.y(), f.x() + f.w() - best.x() - best.w(), f.h()));
                }
                if (best.y() > f.y()) {
                    next.add(new Rect(f.x(), f.y(), f.w(), best.y() - f.y()));
                }
                if (best.y() + best.h() < f.y() + f.h()) {
                    next.add(new Rect(f.x(), best.y() + best.h(), f.w(), f.y() + f.h() - best.y() - best.h()));
                }
            }
            free = prune(next);
        }
        return new Packing(placed, area, biggest(free));
    }

    private static boolean intersects(Rect a, Rect b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    private static List<Rect> prune(List<Rect> rects) {
        List<Rect> out = new ArrayList<>();
        for (int i = 0; i < rects.size(); i++) {
            Rect a = rects.get(i);
            boolean contained = false;
            for (int j = 0; j < rects.size() && !contained; j++) {
                if (i == j) {
                    continue;
                }
                Rect b = rects.get(j);
                boolean inside = a.x() >= b.x() && a.y() >= b.y() && a.x() + a.w() <= b.x() + b.w()
                        && a.y() + a.h() <= b.y() + b.h();
                // identyczne: zostaje tylko pierwszy
                contained = inside && (!a.equals(b) || j < i);
            }
            if (!contained) {
                out.add(a);
            }
        }
        return out;
    }
}
