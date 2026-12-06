package ua.talos.shared.api;

public final class ValidationException extends TalosException {

    public ValidationException(String code, String message) {
        super(code, message);
    }
}
