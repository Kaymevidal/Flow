package io.github.kaymevidal.flow.identity.adapter.cli;

/** The person at the keyboard. The reading methods return null when the input ends. */
interface Terminal {

    String readLine(String prompt);

    /** Nothing typed is shown. The caller clears the array. */
    char[] readPassword(String prompt);

    void print(String message);
}
