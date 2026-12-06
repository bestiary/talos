package ua.talos.shared.api;

public final class UnauthorizedException extends TalosException {

    public UnauthorizedException(String code, String message) {
        super(code, message);
    }
}
