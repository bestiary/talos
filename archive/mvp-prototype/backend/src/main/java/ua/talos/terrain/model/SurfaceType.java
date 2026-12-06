package ua.talos.terrain.model;

public enum SurfaceType {
    OPEN(0, "Відкрита місцевість", 1.0, 0.0, 0.0),
    ROAD(1, "Дорога", 1.45, 0.0, 0.0),
    FOREST(2, "Ліс / лісосмуга", 0.55, 0.45, 0.65),
    WATER(3, "Водойма / річка", 0.0, 0.0, 0.0),
    URBAN(4, "Забудова", 0.85, 0.4, 0.35),
    SWAMP(5, "Болото", 0.3, 0.15, 0.2),
    KSS(6, "КСС (контрольно-слідова смуга)", 0.85, 0.0, 0.0),
    MINEFIELD(7, "Мінне поле", 0.4, 0.0, 0.0),
    TRENCH(8, "Фортифікація / окоп", 0.65, 0.72, 0.55),
    BRIDGE(9, "Міст", 1.3, 0.0, 0.0);

    public final int code;
    public final String label;
    public final double speedMultiplier;
    public final double coverBonus;       // damage reduction (0..1)
    public final double concealmentBonus; // signature reduction (0..1)

    SurfaceType(int code, String label, double speedMultiplier, double coverBonus, double concealmentBonus) {
        this.code = code;
        this.label = label;
        this.speedMultiplier = speedMultiplier;
        this.coverBonus = coverBonus;
        this.concealmentBonus = concealmentBonus;
    }

    public static SurfaceType fromCode(int code) {
        for (SurfaceType s : values()) {
            if (s.code == code) return s;
        }
        return OPEN;
    }
}
