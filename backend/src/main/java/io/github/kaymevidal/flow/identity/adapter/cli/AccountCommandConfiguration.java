package io.github.kaymevidal.flow.identity.adapter.cli;

import java.time.Clock;

import io.github.kaymevidal.flow.identity.AccountCommands;
import io.github.kaymevidal.flow.identity.application.AccountStore;
import io.github.kaymevidal.flow.identity.application.CreateAccount;
import io.github.kaymevidal.flow.identity.application.CreateFirstAccount;
import io.github.kaymevidal.flow.identity.application.IdentityEvents;
import io.github.kaymevidal.flow.identity.application.PasswordHasher;
import io.github.kaymevidal.flow.identity.application.PersonSessions;
import io.github.kaymevidal.flow.identity.application.ResetPassword;

import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Only without a web server: a running server has no bean able to create a first account or reset a password. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnNotWebApplication
class AccountCommandConfiguration {

    @Bean
    CreateFirstAccount createFirstAccount(AccountStore accounts, CreateAccount createAccount) {
        return new CreateFirstAccount(accounts, createAccount);
    }

    @Bean
    ResetPassword resetPassword(AccountStore accounts, PasswordHasher passwords, PersonSessions sessions,
            IdentityEvents events, Clock clock) {
        return new ResetPassword(accounts, passwords, sessions, events, clock);
    }

    @Bean
    AccountCommands accountCommands(CreateFirstAccount createFirstAccount, ResetPassword resetPassword) {
        return new AccountCommandLine(createFirstAccount, resetPassword, ConsoleTerminal.open());
    }
}
