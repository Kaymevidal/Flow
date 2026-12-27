package io.github.kaymevidal.flow.identity;

import java.util.UUID;

/** Public interface of the identity module: who is making the current request, taken only from the session. */
public interface CurrentUser {

    /**
     * @throws IllegalStateException when the request is not authenticated, which the security rules must prevent
     */
    UUID id();
}
