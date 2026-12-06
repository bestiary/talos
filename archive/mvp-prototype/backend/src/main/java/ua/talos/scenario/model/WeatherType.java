package ua.talos.scenario.model;

public enum WeatherType {
    CLEAR(1.0, 1.0, "Ясно"),
    OVERCAST(0.85, 0.95, "Хмарно"),
    FOG(0.35, 0.70, "Туман"),
    RAIN(0.65, 0.80, "Дощ");

    public final double opticalVisibilityMult;
    public final double thermalVisibilityMult;
    public final String label;

    WeatherType(double opticalVisibilityMult, double thermalVisibilityMult, String label) {
        this.opticalVisibilityMult = opticalVisibilityMult;
        this.thermalVisibilityMult = thermalVisibilityMult;
        this.label = label;
    }
}
