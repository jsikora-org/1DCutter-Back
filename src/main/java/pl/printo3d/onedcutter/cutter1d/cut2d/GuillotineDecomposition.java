package pl.printo3d.onedcutter.cutter1d.cut2d;

import java.util.ArrayList;
import java.util.List;

/**
 * Rozkłada ułożenie płyty na sekwencję cięć przez cały kawałek (piła formatowa) i wolne pola (resztki).
 * Działa na jednostkach "napompowanych" o rzaz (patrz Packers). Jeśli ułożenia nie da się tak rozłożyć,
 * zwraca null — wtedy to układ niegilotynowy (tylko CNC). Używane też w testach jako walidator.
 */
final class GuillotineDecomposition {

    record Region(int x, int y, int w, int h) {
    }

    /** Cięcie: horizontal = linia y=pos przez x..x+span; inaczej x=pos przez y..y+span. */
    record RawCut(boolean horizontal, int pos, int from, int span) {
    }

    record Decomposition(List<RawCut> cuts, List<Region> empty) {
    }

    private final List<RawCut> cuts = new ArrayList<>();
    private final List<Region> empty = new ArrayList<>();

    private GuillotineDecomposition() {
    }

    /** @param horizontalFirst preferencja pierwszego poziomu cięć (pasy wzdłuż osi X) */
    static Decomposition of(List<Packers.Placed> placed, int binW, int binH, boolean horizontalFirst) {
        GuillotineDecomposition d = new GuillotineDecomposition();
        if (!d.split(new Region(0, 0, binW, binH), placed, horizontalFirst)) {
            return null;
        }
        return new Decomposition(d.cuts, d.empty);
    }

    private boolean split(Region r, List<Packers.Placed> items, boolean horizontal) {
        if (items.isEmpty()) {
            empty.add(r);
            return true;
        }
        if (items.size() == 1) {
            Packers.Placed p = items.get(0);
            if (p.x() == r.x() && p.y() == r.y() && p.w() == r.w() && p.h() == r.h()) {
                return true;
            }
        }
        for (boolean h : new boolean[] { horizontal, !horizontal }) {
            List<Integer> positions = cutPositions(r, items, h);
            if (positions.isEmpty()) {
                continue;
            }
            int start = h ? r.y() : r.x();
            for (int pos : positions) {
                cuts.add(new RawCut(h, pos, h ? r.x() : r.y(), h ? r.w() : r.h()));
            }
            positions.add(h ? r.y() + r.h() : r.x() + r.w());
            for (int pos : positions) {
                Region slab = h ? new Region(r.x(), start, r.w(), pos - start) : new Region(start, r.y(), pos - start, r.h());
                List<Packers.Placed> inside = new ArrayList<>();
                for (Packers.Placed p : items) {
                    int a = h ? p.y() : p.x();
                    if (a >= start && a < pos) {
                        inside.add(p);
                    }
                }
                if (!split(slab, inside, !h)) {
                    return false;
                }
                start = pos;
            }
            return true;
        }
        return false; // żadne cięcie przez cały kawałek nie omija elementów
    }

    /** Pozycje cięć przez cały region, które nie przecinają żadnego elementu (rosnąco, bez krawędzi regionu). */
    private static List<Integer> cutPositions(Region r, List<Packers.Placed> items, boolean horizontal) {
        int lo = horizontal ? r.y() : r.x();
        int hi = horizontal ? r.y() + r.h() : r.x() + r.w();
        java.util.TreeSet<Integer> candidates = new java.util.TreeSet<>();
        for (Packers.Placed p : items) {
            int a = horizontal ? p.y() : p.x();
            int b = a + (horizontal ? p.h() : p.w());
            if (a > lo) {
                candidates.add(a);
            }
            if (b < hi) {
                candidates.add(b);
            }
        }
        List<Integer> valid = new ArrayList<>();
        for (int c : candidates) {
            boolean crosses = false;
            for (Packers.Placed p : items) {
                int a = horizontal ? p.y() : p.x();
                int b = a + (horizontal ? p.h() : p.w());
                if (a < c && c < b) {
                    crosses = true;
                    break;
                }
            }
            if (!crosses) {
                valid.add(c);
            }
        }
        return valid;
    }
}
