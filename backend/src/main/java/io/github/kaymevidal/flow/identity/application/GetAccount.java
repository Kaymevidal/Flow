package io.github.kaymevidal.flow.identity.application;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.domain.Account;

import org.springframework.stereotype.Service;

@Service
public class GetAccount {

    private final AccountStore accounts;

    public GetAccount(AccountStore accounts) {
        this.accounts = accounts;
    }

    public Account byId(UUID id) {
        return accounts.findById(id).orElseThrow(() -> new IllegalStateException("Session of an unknown account"));
    }
}
