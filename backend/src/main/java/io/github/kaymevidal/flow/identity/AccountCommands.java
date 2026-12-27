package io.github.kaymevidal.flow.identity;

import java.util.Arrays;
import java.util.Optional;

/**
 * Public interface of the identity module: the administration of accounts by someone with access to the machine. It
 * exists only when the application runs without a web server, and talks to the person through the terminal.
 */
public interface AccountCommands {

    /** @return the exit code of the process: zero only when the change was made */
    int run(Command command);

    enum Command {
        CREATE_ACCOUNT("create-account"),
        RESET_PASSWORD("reset-password");

        private final String argument;

        Command(String argument) {
            this.argument = argument;
        }

        public String argument() {
            return argument;
        }

        public static Optional<Command> named(String argument) {
            return Arrays.stream(values()).filter(command -> command.argument.equals(argument)).findFirst();
        }
    }
}
