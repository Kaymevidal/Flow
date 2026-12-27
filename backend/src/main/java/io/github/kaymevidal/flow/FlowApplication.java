package io.github.kaymevidal.flow;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.kaymevidal.flow.identity.AccountCommands;
import io.github.kaymevidal.flow.identity.AccountCommands.Command;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

/** The server, or one of the local account commands when the first argument names it. */
// Excluded so that no default user with a generated password ever exists.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class FlowApplication {

    private static final int USAGE_ERROR = 2;
    private static final String PROFILE_OPTION = "--spring.profiles.active=";

    public static void main(String[] args) {
        if (args.length == 0 || args[0].startsWith("--")) {
            // Otherwise a command written after an option would silently start the server.
            if (Arrays.stream(args).anyMatch(argument -> Command.named(argument).isPresent())) {
                stopWithUsage("O comando precisa ser o primeiro argumento.");
            }
            application().run(args);
            return;
        }
        Optional<Command> command = Command.named(args[0]);
        // The arguments are never repeated back: one of them could be a password.
        if (command.isEmpty()) {
            stopWithUsage("Comando desconhecido.");
        }
        String[] options = Arrays.copyOfRange(args, 1, args.length);
        // Any other option would be ignored in silence, even one like --password.
        if (!Arrays.stream(options).allMatch(option -> option.startsWith(PROFILE_OPTION))) {
            stopWithUsage("Os comandos não recebem dados como argumentos: eles são perguntados no terminal. "
                    + "Se uma senha foi digitada na linha de comando, considere-a exposta e não a use.");
        }
        System.exit(runCommand(command.orElseThrow(), options));
    }

    private static int runCommand(Command command, String[] options) {
        // As an argument it also prevails over the environment, which could otherwise start a web server.
        String[] arguments = Arrays.copyOf(options, options.length + 1);
        arguments[options.length] = "--spring.main.web-application-type=none";
        try (ConfigurableApplicationContext context = commandApplication().run(arguments)) {
            return context.getBean(AccountCommands.class).run(command);
        } catch (RuntimeException exception) {
            System.err.println("Não foi possível iniciar o comando. Nenhuma conta foi alterada.");
            System.err.println("Confira se o banco está em execução e se as variáveis FLOW_DATABASE_* estão corretas. "
                    + "Para ver os detalhes, repita com LOGGING_LEVEL_ROOT=error no ambiente.");
            return 1;
        }
    }

    /** Without a web server, so no port is opened, and silent, so that the questions can be read. */
    static SpringApplication commandApplication() {
        SpringApplication application = application();
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        application.setLogStartupInfo(false);
        application.setDefaultProperties(Map.of("logging.level.root", "off"));
        return application;
    }

    private static SpringApplication application() {
        SpringApplication application = new SpringApplication(FlowApplication.class);
        application.addInitializers(new RequiredDatabaseSettings());
        return application;
    }

    private static void stopWithUsage(String problem) {
        String commands = Arrays.stream(Command.values()).map(Command::argument).collect(Collectors.joining("|"));
        System.err.println(problem);
        System.err.println("Uso: java -jar flow-backend.jar [" + commands + "] [" + PROFILE_OPTION + "perfil]");
        System.exit(USAGE_ERROR);
    }
}
