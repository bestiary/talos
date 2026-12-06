package ua.talos.shared.api;

/**
 * WGS84 geographic coordinate with elevation above sea level (meters).
 */
public record GeoPoint(double latitude, double longitude, double altitudeMeters) {

    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    public GeoPoint {
        if (!Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new ValidationException("INVALID_LATITUDE", "Latitude must be within [-90, 90]: " + latitude);
        }
        if (!Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new ValidationException("INVALID_LONGITUDE", "Longitude must be within [-180, 180]: " + longitude);
        }
        if (!Double.isFinite(altitudeMeters)) {
            throw new ValidationException("INVALID_ALTITUDE", "Altitude must be finite: " + altitudeMeters);
        }
    }

    public static GeoPoint of(double latitude, double longitude) {
        return new GeoPoint(latitude, longitude, 0.0);
    }

    /**
     * Great-circle horizontal distance (Haversine) in meters.
     */
    public double horizontalDistanceMetersTo(GeoPoint other) {
        double lat1 = Math.toRadians(this.latitude);
        double lat2 = Math.toRadians(other.latitude);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(other.longitude - this.longitude);

        double sinLat = Math.sin(dLat / 2.0);
        double sinLon = Math.sin(dLon / 2.0);
        double a = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return EARTH_RADIUS_METERS * c;
    }
}
