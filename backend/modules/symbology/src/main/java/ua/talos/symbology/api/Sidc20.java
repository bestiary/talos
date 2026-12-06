package ua.talos.symbology.api;

import ua.talos.shared.api.ValidationException;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validated 20-digit NATO APP-6D / MIL-STD-2525D Symbol Identification Code (SIDC).
 */
public record Sidc20(
        String code,
        String version,
        String context,
        String standardIdentity,
        String symbolSet,
        String status,
        String hqtfd,
        String amplifier,
        String entity,
        String entityType,
        String entitySubType,
        String modifierOne,
        String modifierTwo
) {

    private static final Pattern TWENTY_DIGITS = Pattern.compile("^[0-9]{20}$");

    private static final Set<String> KNOWN_SYMBOL_SETS = Set.of(
            "00", "01", "02", "05", "06", "10", "11", "15", "20", "25", "27",
            "30", "35", "36", "40", "45", "46", "47", "50", "51", "52", "60"
    );

    public static Sidc20 parse(String raw) {
        if (raw == null) {
            throw new ValidationException("INVALID_SIDC", "SIDC must not be null");
        }
        String trimmed = raw.trim();
        if (!TWENTY_DIGITS.matcher(trimmed).matches()) {
            throw new ValidationException("INVALID_SIDC", "SIDC must be exactly 20 numeric digits: " + trimmed);
        }

        String version = trimmed.substring(0, 2);
        String context = trimmed.substring(2, 3);
        String standardIdentity = trimmed.substring(3, 4);
        String symbolSet = trimmed.substring(4, 6);
        String status = trimmed.substring(6, 7);
        String hqtfd = trimmed.substring(7, 8);
        String amplifier = trimmed.substring(8, 10);
        String entity = trimmed.substring(10, 12);
        String entityType = trimmed.substring(12, 14);
        String entitySubType = trimmed.substring(14, 16);
        String modifierOne = trimmed.substring(16, 18);
        String modifierTwo = trimmed.substring(18, 20);

        if (!"10".equals(version) && !"11".equals(version) && !"13".equals(version)) {
            throw new ValidationException("INVALID_SIDC_VERSION", "Unsupported SIDC version digits: " + version);
        }
        if (context.charAt(0) > '2') {
            throw new ValidationException("INVALID_SIDC_CONTEXT", "Invalid SIDC context digit (expected 0-2): " + context);
        }
        if (standardIdentity.charAt(0) > '6') {
            throw new ValidationException("INVALID_SIDC_IDENTITY", "Invalid SIDC standard identity digit (expected 0-6): " + standardIdentity);
        }
        if (!KNOWN_SYMBOL_SETS.contains(symbolSet)) {
            throw new ValidationException("INVALID_SIDC_SYMBOL_SET", "Unknown APP-6D symbol set: " + symbolSet);
        }
        if (status.charAt(0) > '5') {
            throw new ValidationException("INVALID_SIDC_STATUS", "Invalid SIDC status digit (expected 0-5): " + status);
        }
        if (hqtfd.charAt(0) > '7') {
            throw new ValidationException("INVALID_SIDC_HQTFD", "Invalid SIDC HQ/TF/Dummy digit (expected 0-7): " + hqtfd);
        }

        return new Sidc20(
                trimmed, version, context, standardIdentity, symbolSet, status,
                hqtfd, amplifier, entity, entityType, entitySubType, modifierOne, modifierTwo
        );
    }

    public String mainIconCode() {
        return entity + entityType + entitySubType;
    }
}
