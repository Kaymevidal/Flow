package io.github.kaymevidal.flow.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.IdentityEvent.AccountCreated;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoginFailed;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoginSucceeded;
import io.github.kaymevidal.flow.identity.application.AccountStore.StoredCredential;
import io.github.kaymevidal.flow.identity.domain.Account;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AccountUseCasesTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final String PASSWORD = "  a password with spaces  ";
    private static final EmailAddress EMAIL = new EmailAddress("person@example.test");

    private final AccountStore accounts = mock(AccountStore.class);
    private final PasswordHasher passwords = mock(PasswordHasher.class);
    private final IdentityEvents events = mock(IdentityEvents.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private Authenticate authenticate;
    private CreateAccount createAccount;

    @BeforeEach
    void prepare() {
        when(passwords.hash(anyString())).thenReturn("dummy");
        authenticate = new Authenticate(accounts, passwords, new LoginThrottle(clock), events);
        createAccount = new CreateAccount(accounts, passwords, events, clock);
    }

    @Test
    void createsAnAccountWithTheHashOfTheUntouchedPassword() {
        when(passwords.hash(PASSWORD)).thenReturn("hashed");

        UUID id = createAccount.create(" Person@Example.Test ", PASSWORD);

        ArgumentCaptor<Account> account = ArgumentCaptor.forClass(Account.class);
        verify(accounts).add(account.capture(), eq("hashed"));
        assertThat(account.getValue()).isEqualTo(new Account(id, EMAIL, NOW));
        verify(events).publish(new AccountCreated(id));
    }

    @Test
    void createsNothingForARefusedPassword() {
        assertThatThrownBy(() -> createAccount.create(EMAIL.value(), "short"))
                .isInstanceOf(InvalidPasswordException.class);

        verifyNoInteractions(accounts, events);
    }

    @Test
    void reportsADuplicateAddressAndPublishesNothing() {
        doThrow(new EmailAlreadyInUseException()).when(accounts).add(any(), any());

        assertThatThrownBy(() -> createAccount.create(EMAIL.value(), PASSWORD))
                .isInstanceOf(EmailAlreadyInUseException.class);

        verifyNoInteractions(events);
    }

    @Test
    void authenticatesTheRightPassword() {
        UUID id = storedAccount();
        when(passwords.matches(PASSWORD, "hashed")).thenReturn(true);

        assertThat(authenticate.authenticate(EMAIL.value(), PASSWORD)).isEqualTo(id);

        verify(events).publish(new LoginSucceeded(id));
    }

    @Test
    void refusesAWrongPassword() {
        UUID id = storedAccount();

        assertThatThrownBy(() -> authenticate.authenticate(EMAIL.value(), PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(events).publish(new LoginFailed(id));
    }

    @Test
    void doesTheSameHashingWorkForAnUnknownAccount() {
        when(accounts.findCredential(EMAIL)).thenReturn(Optional.empty());
        // Even a match against the dummy hash must not let anyone in.
        when(passwords.matches(PASSWORD, "dummy")).thenReturn(true);

        assertThatThrownBy(() -> authenticate.authenticate(EMAIL.value(), PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(passwords).matches(PASSWORD, "dummy");
        verify(events).publish(new LoginFailed(null));
    }

    @Test
    void stopsCheckingPasswordsAfterRepeatedFailures() {
        storedAccount();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authenticate.authenticate(EMAIL.value(), PASSWORD))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        assertThatThrownBy(() -> authenticate.authenticate(EMAIL.value(), PASSWORD))
                .isInstanceOf(TooManyAttemptsException.class);

        verify(passwords, times(5)).matches(PASSWORD, "hashed");
        verify(events, never()).publish(any(LoginSucceeded.class));
    }

    @Test
    void failsTheLoginWhenItCannotBeReported() {
        UUID id = storedAccount();
        when(passwords.matches(PASSWORD, "hashed")).thenReturn(true);
        doThrow(new IllegalStateException("audit unavailable")).when(events).publish(new LoginSucceeded(id));

        assertThatThrownBy(() -> authenticate.authenticate(EMAIL.value(), PASSWORD))
                .isInstanceOf(IllegalStateException.class);
    }

    private UUID storedAccount() {
        UUID id = UUID.randomUUID();
        when(accounts.findCredential(EMAIL)).thenReturn(Optional.of(new StoredCredential(id, "hashed")));
        return id;
    }
}
