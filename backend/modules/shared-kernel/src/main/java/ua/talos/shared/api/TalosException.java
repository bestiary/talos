package ua.talos.shared.api;

/**
 * Sealed hierarchy of domain exceptions mapped deterministically to HTTP statuses.
 */
public sealed abstract class TalosException extends RuntimeException
        permits ResourceNotFoundException,
                ConflictException,
                ValidationException,
                UnauthorizedException,
                ForbiddenException {

    private final String code;

    protected TalosException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
