package io.github.kaymevidal.flow.identity.adapter.cli;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import io.github.kaymevidal.flow.identity.AccountCommands;
import io.github.kaymevidal.flow.identity.application.AccountAlreadyExistsException;
import io.github.kaymevidal.flow.identity.application.CreateFirstAccount;
import io.github.kaymevidal.flow.identity.application.ResetPassword;
import io.github.kaymevidal.flow.identity.application.UnknownAccountException;
import io.github.kaymevidal.flow.identity.domain.DisplayName;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;
import io.github.kaymevidal.flow.identity.domain.InvalidDisplayNameException;
import io.github.kaymevidal.flow.identity.domain.InvalidEmailAddressException;
import io.github.kaymevidal.flow.identity.domain.PasswordPolicy;

/** The dialogue of the account commands, in the language of the people who run them. Nothing here is logged. */
class AccountCommandLine implements AccountCommands {

    private static final int ATTEMPTS = 3;
    /** What the console puts in place of bytes it cannot decode, typically under a locale that is not UTF-8. */
    private static final char UNREADABLE = '\uFFFD';
    private static final String UNREADABLE_MESSAGE =
            "Há caracteres que o terminal não reconheceu. Use um terminal configurado em UTF-8.";
    private static final String ALREADY_EXISTS =
            "Já existe uma conta nesta instalação. Para recuperar o acesso, use reset-password.";

    private final CreateFirstAccount createFirstAccount;
    private final ResetPassword resetPassword;
    private final Optional<Terminal> terminal;

    AccountCommandLine(CreateFirstAccount createFirstAccount, ResetPassword resetPassword,
            Optional<Terminal> terminal) {
        this.createFirstAccount = createFirstAccount;
        this.resetPassword = resetPassword;
        this.terminal = terminal;
    }

    @Override
    public int run(Command command) {
        if (terminal.isEmpty()) {
            System.err.println("Este comando precisa de um terminal interativo, para que a senha não apareça na tela "
                    + "nem fique registrada. Execute-o diretamente, sem redirecionar a entrada ou a saída.");
            return 1;
        }
        Terminal person = terminal.get();
        try {
            switch (command) {
                case CREATE_ACCOUNT -> createAccount(person);
                case RESET_PASSWORD -> resetPassword(person);
            }
            return 0;
        } catch (Abandoned abandoned) {
            person.print(abandoned.getMessage() + " Nada foi alterado.");
        } catch (AccountAlreadyExistsException exception) {
            person.print(ALREADY_EXISTS);
        } catch (UnknownAccountException exception) {
            person.print("Não há conta com esse e-mail. Nada foi alterado.");
        } catch (RuntimeException exception) {
            // Only the type: a message or a stack trace could repeat what was typed.
            person.print("A operação falhou (" + exception.getClass().getSimpleName() + "). Nada foi alterado.");
        }
        return 1;
    }

    private void createAccount(Terminal person) {
        if (!createFirstAccount.isAvailable()) {
            throw new AccountAlreadyExistsException();
        }
        DisplayName name = askName(person);
        EmailAddress email = askEmail(person);
        createFirstAccount.create(email.value(), name.value(), askNewPassword(person, email));
        person.print("Conta criada.");
    }

    private void resetPassword(Terminal person) {
        person.print("Pare o servidor antes de continuar: um login simultâneo com a senha antiga poderia permanecer.");
        EmailAddress email = askEmail(person);
        if (!resetPassword.isKnown(email.value())) {
            throw new UnknownAccountException();
        }
        resetPassword.reset(email.value(), askNewPassword(person, email));
        person.print("Senha alterada e todas as sessões encerradas.");
        person.print("Se o servidor estiver em execução e houve muitas tentativas erradas, a espera entre tentativas "
                + "continua valendo até ele ser reiniciado ou o prazo passar.");
    }

    private DisplayName askName(Terminal person) {
        return ask(person, () -> {
            String typed = readLine(person, "Nome: ");
            if (typed.indexOf(UNREADABLE) >= 0) {
                person.print(UNREADABLE_MESSAGE);
                return Optional.empty();
            }
            try {
                return Optional.of(new DisplayName(typed));
            } catch (InvalidDisplayNameException exception) {
                person.print("Nome inválido: use de 1 a " + DisplayName.MAXIMUM_LENGTH
                        + " caracteres, sem caracteres de controle.");
                return Optional.empty();
            }
        });
    }

    private EmailAddress askEmail(Terminal person) {
        return ask(person, () -> {
            String typed = readLine(person, "E-mail: ");
            if (typed.indexOf(UNREADABLE) >= 0) {
                person.print(UNREADABLE_MESSAGE);
                return Optional.empty();
            }
            EmailAddress email;
            try {
                email = new EmailAddress(typed);
            } catch (InvalidEmailAddressException exception) {
                person.print("E-mail inválido.");
                return Optional.empty();
            }
            String answer = readLine(person, "Confirma o e-mail " + email.value() + "? [s/N] ");
            boolean confirmed = answer.strip().toLowerCase(Locale.ROOT).matches("s|sim");
            return confirmed ? Optional.of(email) : Optional.empty();
        });
    }

    private String askNewPassword(Terminal person, EmailAddress email) {
        person.print("A senha precisa ter de " + PasswordPolicy.MINIMUM_LENGTH + " a " + PasswordPolicy.MAXIMUM_LENGTH
                + " caracteres. Ela não aparece enquanto é digitada.");
        return ask(person, () -> {
            char[] first = readPassword(person, "Nova senha: ");
            char[] second = null;
            try {
                // The hasher takes a String, so a copy that cannot be cleared is unavoidable.
                String password = new String(first);
                if (password.indexOf(UNREADABLE) >= 0) {
                    person.print(UNREADABLE_MESSAGE);
                    return Optional.empty();
                }
                Optional<PasswordPolicy.Rule> broken = PasswordPolicy.brokenRule(password, email);
                if (broken.isPresent()) {
                    person.print(explain(broken.get()));
                    return Optional.empty();
                }
                second = readPassword(person, "Repita a senha: ");
                if (!Arrays.equals(first, second)) {
                    person.print("As senhas não são iguais.");
                    return Optional.empty();
                }
                return Optional.of(password);
            } finally {
                Arrays.fill(first, '\0');
                if (second != null) {
                    Arrays.fill(second, '\0');
                }
            }
        });
    }

    private static String explain(PasswordPolicy.Rule rule) {
        return switch (rule) {
            case TOO_SHORT -> "Senha curta demais: use pelo menos " + PasswordPolicy.MINIMUM_LENGTH + " caracteres.";
            case TOO_LONG -> "Senha longa demais: use no máximo " + PasswordPolicy.MAXIMUM_LENGTH + " caracteres.";
            case BLANK -> "A senha não pode ser feita só de espaços.";
            case SINGLE_REPEATED_CHARACTER -> "A senha não pode repetir um único caractere.";
            case SAME_AS_EMAIL -> "A senha não pode ser igual ao e-mail.";
        };
    }

    /** Repeats a question a limited number of times, until it gets a usable answer. */
    private static <T> T ask(Terminal person, Supplier<Optional<T>> question) {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            Optional<T> answer = question.get();
            if (answer.isPresent()) {
                return answer.get();
            }
        }
        throw new Abandoned("Muitas tentativas.");
    }

    private static String readLine(Terminal person, String prompt) {
        String line = person.readLine(prompt);
        if (line == null) {
            throw new Abandoned("A entrada foi encerrada.");
        }
        return line;
    }

    private static char[] readPassword(Terminal person, String prompt) {
        char[] password = person.readPassword(prompt);
        if (password == null) {
            throw new Abandoned("A entrada foi encerrada.");
        }
        return password;
    }

    private static class Abandoned extends RuntimeException {

        Abandoned(String message) {
            super(message);
        }
    }
}
