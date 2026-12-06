package ua.talos.shared.api;

public final class ResourceNotFoundException extends TalosException {

    public ResourceNotFoundException(String code, String message) {
        super(code, message);
    }
}
