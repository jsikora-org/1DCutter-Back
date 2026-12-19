package pl.printo3d.onedcutter.cutter1d.algorithms;

/** Dostępne metody rozkroju (pole CutOptions.algorithm). */
public enum Algorithm {
    /** First Fit Decreasing — oryginalny, najszybszy (ResolveService.firstFit). */
    FIRST_FIT(false),
    /** Best Fit Decreasing + dopasowanie długości surowca. */
    BEST_FIT(false),
    /** Pierwszy autorski algorytm: losowe zamiany kolejności + First Fit (ResolveService.newAlgo). Zostawiony jako historia. */
    LEGACY(true),
    /** Minimalny odpad/koszt: generowanie kolumn (Gilmore–Gomory) + zaokrąglanie sekwencyjne. */
    MIN_WASTE(true),
    /** Najmniej różnych rozkrojów przy odpadzie bliskim minimum: Sequential Heuristic Procedure (Haessler). */
    MIN_PATTERNS(true);

    /** Wymaga zalogowania (cięższe obliczeniowo). */
    public final boolean loggedOnly;

    Algorithm(boolean loggedOnly) {
        this.loggedOnly = loggedOnly;
    }

    public static Algorithm parse(String value, boolean legacyFlag) {
        if (value != null) {
            try {
                return Algorithm.valueOf(value);
            } catch (IllegalArgumentException ignored) {
                // nieznana wartość -> domyślny
            }
        }
        return legacyFlag ? LEGACY : FIRST_FIT;
    }
}
