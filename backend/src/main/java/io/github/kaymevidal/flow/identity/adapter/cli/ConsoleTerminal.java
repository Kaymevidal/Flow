package io.github.kaymevidal.flow.identity.adapter.cli;

import java.io.Console;
import java.util.Optional;

/** The real terminal. There is no fallback: reading a password from standard input would echo it or keep it. */
class ConsoleTerminal implements Terminal {

    private final Console console;

    private ConsoleTerminal(Console console) {
        this.console = console;
    }

    static Optional<Terminal> open() {
        Console console = System.console();
        return console == null || !isTerminal(console) ? Optional.empty() : Optional.of(new ConsoleTerminal(console));
    }

    /** From Java 22 on a console exists even when redirected, and only this method, absent in 21, tells. */
    private static boolean isTerminal(Console console) {
        try {
            return (boolean) Console.class.getMethod("isTerminal").invoke(console);
        } catch (NoSuchMethodException exception) {
            return true;
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    @Override
    public String readLine(String prompt) {
        return console.readLine("%s", prompt);
    }

    @Override
    public char[] readPassword(String prompt) {
        return console.readPassword("%s", prompt);
    }

    @Override
    public void print(String message) {
        console.printf("%s%n", message);
        console.flush();
    }
}
