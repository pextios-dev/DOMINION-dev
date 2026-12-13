package io.github.pextiosdev.dominion.paper;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

class ArchitectureTest {
    private static final JavaClasses CLASSES =
            new ClassFileImporter().importPackages("io.github.pextiosdev.dominion");

    @Test
    void gameRulesKnowNeitherMinecraftNorSql() {
        noClasses().that().resideInAnyPackage("..dominion.api..", "..dominion.core..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.bukkit..", "io.papermc..", "java.sql..", "..dominion.persistence..",
                        "..dominion.paper..")
                .check(CLASSES);
    }

    @Test
    void persistenceDoesNotKnowMinecraft() {
        noClasses().that().resideInAPackage("..dominion.persistence..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.bukkit..", "io.papermc..", "..dominion.paper..")
                .check(CLASSES);
    }
}
