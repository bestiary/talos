package ua.talos.shared.api;

import java.util.Optional;

/**
 * Dependency-inversion port allowing lower-level modules (symbology, assets, catalog, etc.)
 * to inspect the current user without depending on the iam module.
 */
public interface CurrentUserProvider {

    Optional<AuthenticatedUser> currentUser();
}
