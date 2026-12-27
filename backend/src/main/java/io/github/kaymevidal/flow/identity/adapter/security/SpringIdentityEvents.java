package io.github.kaymevidal.flow.identity.adapter.security;

import io.github.kaymevidal.flow.identity.IdentityEvent;
import io.github.kaymevidal.flow.identity.application.IdentityEvents;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
class SpringIdentityEvents implements IdentityEvents {

    private final ApplicationEventPublisher publisher;

    SpringIdentityEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(IdentityEvent event) {
        publisher.publishEvent(event);
    }
}
