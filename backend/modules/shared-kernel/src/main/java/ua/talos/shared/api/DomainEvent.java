package ua.talos.shared.api;

import java.time.Instant;

/**
 * Base contract for inter-module domain events published via Spring Modulith / ApplicationEventPublisher.
 */
public interface DomainEvent {

    Instant occurredAt();

    String eventType();
}
