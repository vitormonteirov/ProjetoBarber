package dev.vitor.barbearia.ProjetoBarber;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Fronteiras de pacotes (AGENTS.md §4 "DAG Estrito — Zero Ciclos") verificadas automaticamente.
 * Sem este teste, ciclos como agendamento <-> cliente e agendamento <-> expediente entravam sem alarde.
 */
class ArquiteturaPacotesTest {

    private static final String BASE = "dev.vitor.barbearia.ProjetoBarber";
    private static JavaClasses classes;

    @BeforeAll
    static void importar() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(BASE);
    }

    @Test
    @DisplayName("Pacotes de domínio não possuem dependências cíclicas")
    void pacotesSemCiclos() {
        slices().matching(BASE + ".(*)..")
                .should().beFreeOfCycles()
                .check(classes);
    }

    @Test
    @DisplayName("fidelidade, historico, usuario e agendamento.event são folhas (sem dependências internas)")
    void pacotesFolha() {
        for (String folha : new String[]{"fidelidade", "historico", "usuario", "agendamento.event"}) {
            noClasses().that().resideInAPackage(BASE + "." + folha + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            BASE + ".agendamento", BASE + ".auth..", BASE + ".barbeiro..", BASE + ".cliente..",
                            BASE + ".config..", BASE + ".exceptions..", BASE + ".expediente..", BASE + ".gestor..",
                            BASE + ".notificacao..", BASE + ".security..", BASE + ".senha..", BASE + ".servico..")
                    .because("o pacote " + folha + " deve permanecer uma folha do grafo de dependências")
                    .check(classes);
        }
    }

    @Test
    @DisplayName("barbeiro e cliente não importam agendamento nem historico")
    void barbeiroEClienteDesacoplados() {
        noClasses().that().resideInAnyPackage(BASE + ".barbeiro..", BASE + ".cliente..")
                .should().dependOnClassesThat().resideInAnyPackage(BASE + ".agendamento..", BASE + ".historico..")
                .check(classes);
    }
}
