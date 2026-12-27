package io.github.kaymevidal.flow.identity.adapter.cli;

import static io.github.kaymevidal.flow.identity.AccountCommands.Command.CREATE_ACCOUNT;
import static io.github.kaymevidal.flow.identity.AccountCommands.Command.RESET_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

import io.github.kaymevidal.flow.identity.application.AccountAlreadyExistsException;
import io.github.kaymevidal.flow.identity.application.CreateFirstAccount;
import io.github.kaymevidal.flow.identity.application.ResetPassword;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccountCommandLineTest {

    private static final String PASSWORD = "correct horse battery staple";
    private static final String EMAIL = "person@example.test";

    private final CreateFirstAccount createFirstAccount = mock(CreateFirstAccount.class);
    private final ResetPassword resetPassword = mock(ResetPassword.class);
    private final FakeTerminal terminal = new FakeTerminal();
    private final AccountCommandLine commands =
            new AccountCommandLine(createFirstAccount, resetPassword, Optional.of(terminal));

    @BeforeEach
    void prepare() {
        when(createFirstAccount.isAvailable()).thenReturn(true);
        when(resetPassword.isKnown(EMAIL)).thenReturn(true);
    }

    @Test
    void createsTheAccountWithTheNormalizedValuesAfterConfirmation() {
        terminal.types("  Maria  ", " Person@Example.TEST ", "s", PASSWORD, PASSWORD);

        assertThat(commands.run(CREATE_ACCOUNT)).isZero();

        verify(createFirstAccount).create(EMAIL, "Maria", PASSWORD);
        assertThat(terminal.output()).contains("Confirma o e-mail " + EMAIL + "?").doesNotContain(PASSWORD);
        assertThat(terminal.handedOut).hasSize(2).allSatisfy(typed -> assertThat(typed).containsOnly('\0'));
    }

    @Test
    void asksTheAddressAgainWhenItIsNotConfirmed() {
        terminal.types("Maria", "wrong@example.test", "n", EMAIL, "sim", PASSWORD, PASSWORD);

        assertThat(commands.run(CREATE_ACCOUNT)).isZero();

        verify(createFirstAccount).create(EMAIL, "Maria", PASSWORD);
    }

    @Test
    void writesNothingWithoutConfirmation() {
        terminal.types("Maria", EMAIL, "", EMAIL, "n", EMAIL, "no");

        assertThat(commands.run(CREATE_ACCOUNT)).isEqualTo(1);

        verify(createFirstAccount, never()).create(any(), any(), any());
        assertThat(terminal.output()).contains("Muitas tentativas. Nada foi alterado.");
    }

    @Test
    void letsThePersonCorrectMistakes() {
        terminal.types(" ", "Maria", "not-an-address", EMAIL, "s", "short", PASSWORD, PASSWORD + "x", PASSWORD,
                PASSWORD);

        assertThat(commands.run(CREATE_ACCOUNT)).isZero();

        assertThat(terminal.output())
                .contains("Nome inválido", "E-mail inválido", "Senha curta demais", "não são iguais")
                .doesNotContain(PASSWORD, "short");
    }

    @ParameterizedTest
    @ValueSource(strings = {"short", "aaaaaaaaaaaaaaaaaaaa", "                    ", "unreadable \uFFFD password"})
    void givesUpAfterThreeRefusedPasswords(String password) {
        terminal.types("Maria", EMAIL, "s", password, password, password, PASSWORD, PASSWORD);

        assertThat(commands.run(CREATE_ACCOUNT)).isEqualTo(1);

        verify(createFirstAccount, never()).create(any(), any(), any());
        assertThat(terminal.output()).contains("Muitas tentativas");
    }

    @Test
    void stopsWhenTheInputEnds() {
        for (String[] typed : new String[][] {{}, {"Maria"}, {"Maria", EMAIL}, {"Maria", EMAIL, "s"},
                {"Maria", EMAIL, "s", PASSWORD}}) {
            FakeTerminal ended = new FakeTerminal();
            ended.types(typed);

            assertThat(new AccountCommandLine(createFirstAccount, resetPassword, Optional.of(ended))
                    .run(CREATE_ACCOUNT)).isEqualTo(1);

            assertThat(ended.output()).contains("A entrada foi encerrada. Nada foi alterado.");
        }
        verify(createFirstAccount, never()).create(any(), any(), any());
    }

    @Test
    void asksNothingWhenAnAccountAlreadyExists() {
        when(createFirstAccount.isAvailable()).thenReturn(false);

        assertThat(commands.run(CREATE_ACCOUNT)).isEqualTo(1);

        assertThat(terminal.prompts).isEmpty();
        assertThat(terminal.output()).contains("Já existe uma conta").doesNotContain("@");
    }

    @Test
    void reportsAnAccountCreatedMeanwhile() {
        doThrow(new AccountAlreadyExistsException()).when(createFirstAccount).create(EMAIL, "Maria", PASSWORD);
        terminal.types("Maria", EMAIL, "s", PASSWORD, PASSWORD);

        assertThat(commands.run(CREATE_ACCOUNT)).isEqualTo(1);

        assertThat(terminal.output()).contains("Já existe uma conta");
    }

    @Test
    void namesOnlyTheKindOfAnUnexpectedFailure() {
        doThrow(new IllegalStateException("detail with " + EMAIL)).when(resetPassword).reset(EMAIL, PASSWORD);
        terminal.types(EMAIL, "s", PASSWORD, PASSWORD);

        assertThat(commands.run(RESET_PASSWORD)).isEqualTo(1);

        assertThat(terminal.messages).last().asString().contains("IllegalStateException").doesNotContain("detail");
    }

    @Test
    void resetsThePassword() {
        terminal.types(EMAIL, "s", PASSWORD, PASSWORD);

        assertThat(commands.run(RESET_PASSWORD)).isZero();

        verify(resetPassword).reset(EMAIL, PASSWORD);
        assertThat(terminal.output()).doesNotContain(PASSWORD);
    }

    @Test
    void asksNoPasswordForAnUnknownAddress() {
        terminal.types("nobody@example.test", "s", PASSWORD, PASSWORD);

        assertThat(commands.run(RESET_PASSWORD)).isEqualTo(1);

        verify(resetPassword, never()).reset(any(), any());
        assertThat(terminal.handedOut).isEmpty();
        assertThat(terminal.output()).contains("Não há conta");
    }

    @Test
    void refusesToRunWithoutATerminal() {
        assertThat(new AccountCommandLine(createFirstAccount, resetPassword, Optional.empty()).run(CREATE_ACCOUNT))
                .isEqualTo(1);

        verifyNoInteractions(createFirstAccount, resetPassword);
    }

    private static final class FakeTerminal implements Terminal {

        private final Deque<String> input = new LinkedList<>();
        final List<String> prompts = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        final List<char[]> handedOut = new ArrayList<>();

        void types(String... lines) {
            input.addAll(Arrays.asList(lines));
        }

        String output() {
            return String.join("\n", prompts) + "\n" + String.join("\n", messages);
        }

        @Override
        public String readLine(String prompt) {
            prompts.add(prompt);
            return input.poll();
        }

        @Override
        public char[] readPassword(String prompt) {
            prompts.add(prompt);
            String line = input.poll();
            if (line == null) {
                return null;
            }
            char[] typed = line.toCharArray();
            handedOut.add(typed);
            return typed;
        }

        @Override
        public void print(String message) {
            messages.add(message);
        }
    }
}
