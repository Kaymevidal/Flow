package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The real main method in a process of its own, where there is no terminal. */
@Testcontainers
class AccountCommandProcessIT {

    private static final String SECRET = "a password typed as an argument";

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @TempDir
    private Path directory;

    private record Outcome(int exitCode, String output) {
    }

    @ParameterizedTest
    @ValueSource(strings = {"create-account", "reset-password"})
    void refusesToRunWithoutATerminalAndCreatesNothing(String command) throws Exception {
        Outcome outcome = run(command);

        assertThat(outcome.exitCode()).isEqualTo(1);
        assertThat(outcome.output()).contains("terminal interativo").doesNotContain("Tomcat", "Exception");
        assertThat(count("flow.users")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {SECRET, "--password=" + SECRET, "--password", "--spring.main.web-application-type=servlet"})
    void refusesDataGivenAsArgumentsWithoutRepeatingIt(String argument) throws Exception {
        Outcome outcome = run("create-account", argument);

        assertThat(outcome.exitCode()).isEqualTo(2);
        assertThat(outcome.output()).contains("não recebem dados como argumentos").doesNotContain(SECRET);
    }

    @Test
    void startsNoServerForAnUnknownOrMisplacedCommand() throws Exception {
        for (String[] arguments : new String[][] {{"create-acount"}, {"--server.port=0", "create-account"}}) {
            Outcome outcome = run(arguments);

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Uso:").doesNotContain("create-acount", "Tomcat");
        }
    }

    @Test
    void explainsAnUnreachableDatabaseWithoutTechnicalNoise() throws Exception {
        Outcome outcome = run(Map.of("FLOW_DATABASE_URL", "jdbc:postgresql://127.0.0.1:1/flow"), "create-account");

        assertThat(outcome.exitCode()).isEqualTo(1);
        assertThat(outcome.output()).startsWith("Não foi possível iniciar o comando.").hasLineCount(2);
    }

    @Test
    void opensNoServerEvenWhenTheEnvironmentAsksForOne() throws Exception {
        Outcome outcome = run(Map.of("SPRING_MAIN_WEB_APPLICATION_TYPE", "servlet", "LOGGING_LEVEL_ROOT", "info"),
                "create-account");

        assertThat(outcome.output()).contains("terminal interativo").doesNotContain("Tomcat");
    }

    private Outcome run(String... arguments) throws IOException, InterruptedException {
        return run(Map.of(), arguments);
    }

    private Outcome run(Map<String, String> environment, String... arguments)
            throws IOException, InterruptedException {
        // Without the test classes, whose configurations the component scan would otherwise pick up.
        String classPath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
                .filter(entry -> !entry.endsWith("test-classes"))
                .collect(Collectors.joining(File.pathSeparator));
        List<String> line = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", classPath,
                FlowApplication.class.getName()));
        line.addAll(List.of(arguments));
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(line).redirectErrorStream(true).redirectOutput(output.toFile());
        builder.environment().put("FLOW_DATABASE_URL", DATABASE.getJdbcUrl());
        builder.environment().put("FLOW_DATABASE_USERNAME", DATABASE.getUsername());
        builder.environment().put("FLOW_DATABASE_PASSWORD", DATABASE.getPassword());

        builder.environment().putAll(environment);

        Process process = builder.start();
        process.getOutputStream().close();
        try {
            assertThat(process.waitFor(90, TimeUnit.SECONDS)).isTrue();
        } finally {
            process.destroyForcibly();
        }
        return new Outcome(process.exitValue(), Files.readString(output, StandardCharsets.UTF_8));
    }

    /** The command migrated the database before refusing, so the table exists. */
    private static long count(String table) throws SQLException {
        try (Connection connection = DriverManager.getConnection(DATABASE.getJdbcUrl(), DATABASE.getUsername(),
                DATABASE.getPassword());
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("SELECT count(*) FROM " + table)) {
            result.next();
            return result.getLong(1);
        }
    }
}
