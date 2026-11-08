package com.facturacion.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Reglas de dependencia de Clean Architecture: las dependencias apuntan hacia el dominio. */
@AnalyzeClasses(packages = "com.facturacion", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaTest {

    @ArchTest
    static final ArchRule elDominioNoDependeDeNadaExterno = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..application..", "..infrastructure..", "..presentation..",
                    "org.springframework..", "jakarta..", "tools.jackson..", "com.fasterxml..", "org.bouncycastle..");

    @ArchTest
    static final ArchRule laAplicacionNoDependeDeAdaptadoresNiFrameworks = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..infrastructure..", "..presentation..", "org.springframework..", "jakarta..", "tools.jackson..");

    @ArchTest
    static final ArchRule laPresentacionNoUsaInfraestructura = noClasses()
            .that().resideInAPackage("..presentation..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule laInfraestructuraNoUsaPresentacion = noClasses()
            .that().resideInAPackage("..infrastructure..")
            .should().dependOnClassesThat().resideInAPackage("..presentation..");
}
