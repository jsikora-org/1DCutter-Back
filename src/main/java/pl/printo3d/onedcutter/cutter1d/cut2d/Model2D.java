package pl.printo3d.onedcutter.cutter1d.cut2d;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Dane wejściowe i wynik rozkroju 2D (API i zapis projektu jako JSON). Wymiary w mm.
 * Długość = wymiar wzdłuż słoju / dłuższej krawędzi płyty (oś X), szerokość = oś Y.
 */
public final class Model2D {

    private Model2D() {
    }

    /** Płyta (materiał arkuszowy). quantity null = bez limitu. */
    /** offcut = resztka z magazynu — zużywana w pierwszej kolejności. */
    public record Sheet(String name, Double length, Double width, Double thickness, String material, Integer quantity,
            Double price, Boolean offcut) {
        public Sheet(String name, Double length, Double width, Double thickness, String material, Integer quantity, Double price) {
            this(name, length, width, thickness, material, quantity, price, null);
        }
    }

    /**
     * Formatka. grain = zachowaj kierunek słoju (bez obrotu). edgeL1/edgeL2 = okleina na krawędziach długich
     * (wzdłuż długości), edgeW1/edgeW2 = na krótkich.
     * outline = narożniki [wzdłuż długości, wzdłuż szerokości] formatki, która nie jest prostokątem; długość × szerokość
     * to wtedy prostokąt, z którego się ją wycina, i ten prostokąt układa optymalizator. null = zwykły prostokąt.
     */
    public record Part(String name, Double length, Double width, Double thickness, String material, Integer quantity,
            Boolean grain, Boolean edgeL1, Boolean edgeL2, Boolean edgeW1, Boolean edgeW2,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<List<Double>> outline) {
        public Part(String name, Double length, Double width, Double thickness, String material, Integer quantity,
                Boolean grain, Boolean edgeL1, Boolean edgeL2, Boolean edgeW1, Boolean edgeW2) {
            this(name, length, width, thickness, material, quantity, grain, edgeL1, edgeL2, edgeW1, edgeW2, null);
        }
    }

    /** firstCut: LENGTH (pasy wzdłuż długości płyty), WIDTH (w poprzek), AUTO. */
    public record Options(Double kerf, Double trim, Boolean guillotine, String firstCut, Boolean price,
            Double edgeThickness, Boolean subtractEdge, Double minOffcutLength, Double minOffcutWidth) {
    }

    public record Input(List<Sheet> sheets, List<Part> parts, Options options) {
    }

    // ---------- wynik ----------

    public record PlacedPart(int partIndex, String name, double x, double y, double length, double width,
            boolean rotated) {
    }

    public record Cut(int order, double x1, double y1, double x2, double y2, double length) {
    }

    public record Offcut(double x, double y, double length, double width, boolean usable) {
    }

    /** Jeden rozkrój płyty; count = ile identycznych płyt tak ciąć. cuts null = układ niegilotynowy. */
    public record SheetLayout(int stockIndex, String name, double length, double width, double trim, int count,
            List<PlacedPart> parts, List<Cut> cuts, List<Offcut> offcuts, double partsArea, double utilization) {
    }

    public record UnplacedPart(int partIndex, String name, double length, double width, int count, String reason) {
    }

    public record StockUsage(int stockIndex, String name, double length, double width, int used, Integer available,
            double cost) {
    }

    public record Summary(int sheets, int parts, double sheetArea, double partsArea, double utilization,
            double wasteArea, double usableOffcutArea, double cost, int cuts, double cutLength, double edgeBanding,
            boolean guillotine, long timeMs) {
    }

    public record Result(List<SheetLayout> sheets, List<UnplacedPart> unplaced, List<StockUsage> stock,
            Summary summary) {
    }
}
