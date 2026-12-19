package pl.printo3d.onedcutter.cutter1d.models.project;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import lombok.Getter;
import lombok.Setter;

/**
 * Model zawierajacy ustawienia uzytkownika - dla kazdego rozkroju osobne <p>
 * {@code boolean optionStackResult} - Czy stackujemy wyniki <p>
 * {@code Double optionSzrank} - Szerokosc ciecia / pily <p>
 * {@code boolean optionPrice} - Czy liczymy koszty <p>
 * {@code boolean optionAlgo} - Drugi algorytm <p>
 */
@Entity
@Getter
@Setter
public class CutOptions {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private boolean optionStackResult;
    private Double optionSzrank;
    private boolean optionPrice;
    private boolean optionAlgo;
    private Integer optionIterations;
    /** Nazwa z enuma Algorithm; null = zgodnie z optionAlgo (stare projekty). */
    private String algorithm;
    /** MIN_PATTERNS: dopuszczalny dodatkowy materiał względem minimum, w procentach. */
    private Double optionWasteTolerance;
    /** Resztki krótsze = odpad, dłuższe = do magazynu (tylko prezentacja). */
    private Double optionMinOffcut;


    public CutOptions() {
    }

    public void copyFrom(CutOptions other) {
        this.optionStackResult = other.isOptionStackResult();
        this.optionSzrank = other.getOptionSzrank();
        this.optionPrice = other.isOptionPrice();
        this.optionAlgo = other.isOptionAlgo();
        this.optionIterations = other.getOptionIterations();
        this.algorithm = other.getAlgorithm();
        this.optionWasteTolerance = other.getOptionWasteTolerance();
        this.optionMinOffcut = other.getOptionMinOffcut();
    }

    public CutOptions(boolean optionStackResult, Double optionSzrank, boolean optionPrice, boolean optionAlgo, Integer optionIterations) {
        this.optionStackResult = optionStackResult;
        this.optionSzrank = optionSzrank;
        this.optionPrice = optionPrice;
        this.optionAlgo = optionAlgo;
        this.optionIterations = optionIterations;
    }
}
