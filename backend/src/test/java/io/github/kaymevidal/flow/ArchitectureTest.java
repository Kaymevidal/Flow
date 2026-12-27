package io.github.kaymevidal.flow;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/** The module and layer limits of docs/ARCHITECTURE.md. */
@AnalyzeClasses(packages = ArchitectureTest.ROOT, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT = "io.github.kaymevidal.flow";

    private static final String IDENTITY = ROOT + ".identity";
    private static final String AUDIT = ROOT + ".audit";
    private static final String TASKS = ROOT + ".tasks";

    /*
     * A domain may also use the types directly in its own module package: they are the public interface of the module
     * (the audit domain holds an AuditEntry). The next rule keeps those types as pure as the domain itself.
     */
    @ArchTest
    static final ArchRule identityDomainIsPure = pureDomain(IDENTITY);

    @ArchTest
    static final ArchRule auditDomainIsPure = pureDomain(AUDIT);

    @ArchTest
    static final ArchRule tasksDomainIsPure = pureDomain(TASKS);

    @ArchTest
    static final ArchRule identityInterfaceIsPure = pureInterface(IDENTITY);

    @ArchTest
    static final ArchRule auditInterfaceIsPure = pureInterface(AUDIT);

    @ArchTest
    static final ArchRule applicationDoesNotKnowAdaptersOrTheirTechnology = noClasses()
            .that().resideInAPackage(ROOT + ".*.application..")
            .should().dependOnClassesThat().resideInAnyPackage(ROOT + ".*.adapter..",
                    "org.springframework.web..", "org.springframework.http..", "org.springframework.jdbc..",
                    "org.springframework.security..", "org.springframework.session..",
                    "java.sql..", "javax.sql..", "jakarta.servlet..", "org.postgresql..");

    @ArchTest
    static final ArchRule identityDependsOnNoOtherModule = independent(IDENTITY);

    @ArchTest
    static final ArchRule auditDependsOnNoOtherModule = independent(AUDIT);

    @ArchTest
    static final ArchRule tasksUsesOnlyThePublicInterfaceOfIdentityAndAudit = noClasses()
            .that().resideInAPackage(TASKS + "..")
            .should().dependOnClassesThat(resideInAnyPackage(IDENTITY + ".*..", AUDIT + ".*.."));

    @ArchTest
    static final ArchRule modulesHaveNoCycles = slices().matching(ROOT + ".(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule onlyTheRootPackageAndTasksKnowBothIdentityAndAudit = classes()
            .that().resideOutsideOfPackage(TASKS + "..")
            .and(describe("are not in the root package", type -> !type.getPackageName().equals(ROOT)))
            .should(notDependOnBoth(IDENTITY, AUDIT));

    /* Creating an account and resetting a password are for the local command, never for a request. */
    @ArchTest
    static final ArchRule onlyTheCommandUsesTheAdministrativeUseCases = noClasses()
            .that().resideOutsideOfPackages(IDENTITY + ".adapter.cli..", IDENTITY + ".application..")
            .should().dependOnClassesThat().haveNameMatching(".*\\.(CreateAccount|CreateFirstAccount|ResetPassword)");

    private static ArchRule pureDomain(String module) {
        return classes().that().resideInAPackage(module + ".domain..")
                .should().onlyDependOnClassesThat(
                        jdk().or(resideInAPackage(module + ".domain..")).or(resideInAPackage(module)));
    }

    private static ArchRule pureInterface(String module) {
        return classes().that().resideInAPackage(module)
                .should().onlyDependOnClassesThat(jdk().or(resideInAPackage(module)));
    }

    private static DescribedPredicate<JavaClass> jdk() {
        // Arrays and primitives have no package of their own to speak of.
        return describe("belong to the JDK", type -> {
            JavaClass element = type.isArray() ? type.getBaseComponentType() : type;
            return element.isPrimitive() || element.getPackageName().startsWith("java.");
        });
    }

    /** Neither another module nor the root package, which wires modules together. */
    private static ArchRule independent(String module) {
        return noClasses().that().resideInAPackage(module + "..")
                .should().dependOnClassesThat(
                        resideInAPackage(ROOT + "..").and(DescribedPredicate.not(resideInAPackage(module + ".."))));
    }

    private static ArchCondition<JavaClass> notDependOnBoth(String first, String second) {
        return new ArchCondition<>("not depend on both " + first + " and " + second) {
            @Override
            public void check(JavaClass type, ConditionEvents events) {
                if (dependsOn(type, first) && dependsOn(type, second)) {
                    events.add(SimpleConditionEvent.violated(type, type.getName() + " knows both"));
                }
            }
        };
    }

    private static boolean dependsOn(JavaClass type, String module) {
        return type.getDirectDependenciesFromSelf().stream()
                .map(Dependency::getTargetClass)
                .map(JavaClass::getPackageName)
                .anyMatch(name -> name.equals(module) || name.startsWith(module + "."));
    }
}
