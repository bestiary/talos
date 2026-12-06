package ua.talos.shared.api;

public final class ConflictException extends TalosException {

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
