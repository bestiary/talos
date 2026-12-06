package ua.talos.shared.api;

public final class ForbiddenException extends TalosException {

    public ForbiddenException(String code, String message) {
        super(code, message);
    }
}
