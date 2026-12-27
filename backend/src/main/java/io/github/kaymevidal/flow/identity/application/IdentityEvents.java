package io.github.kaymevidal.flow.identity.application;

import io.github.kaymevidal.flow.identity.IdentityEvent;

/** Delivery is synchronous: a listener that fails makes publishing fail. */
public interface IdentityEvents {

    void publish(IdentityEvent event);
}
