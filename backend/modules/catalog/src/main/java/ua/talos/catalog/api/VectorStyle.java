package ua.talos.catalog.api;

public record VectorStyle(
        String fillColor,
        String strokeColor,
        double opacity
) {
    public VectorStyle {
        fillColor = (fillColor == null || fillColor.isBlank()) ? "#4b5058" : fillColor.trim();
        strokeColor = (strokeColor == null || strokeColor.isBlank()) ? "#2f3339" : strokeColor.trim();
    }

    public static VectorStyle defaultStyle() {
        return new VectorStyle("#4b5058", "#2f3339", 0.75);
    }
}
