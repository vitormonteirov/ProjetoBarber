package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Executa de fato a query de busca de clientes contra PostgreSQL 16: a primeira versão (com
 * FUNCTION('regexp_replace')) passava nos testes unitários e só quebrava na validação do Hibernate.
 */
@SpringBootTest
class ClienteBuscaIntegrationTest {

    @Autowired private ClienteService clienteService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private AgendamentoRepository agendamentoRepository;
    @Autowired private AtendimentoHistoricoRepository historicoRepository;

    private final PageRequest pagina = PageRequest.of(0, 20, Sort.by("nome"));

    @BeforeEach
    void setUp() {
        historicoRepository.deleteAll();
        agendamentoRepository.deleteAll();
        clienteRepository.deleteAll();
        clienteRepository.save(ClienteModel.builder()
                .nome("João Silva").email("joao.busca@ex.com").telefone("(81) 99999-1234").ativo(true).build());
        clienteRepository.save(ClienteModel.builder()
                .nome("Maria 100% Fiel").email("maria_busca@ex.com").telefone("+55 81 98888.7777").ativo(true).build());
        clienteRepository.save(ClienteModel.builder()
                .nome("Pedro Inativo").email("pedro.busca@ex.com").telefone("81977776666").ativo(false).build());
    }

    private List<String> nomes(String termo, boolean apenasAtivos) {
        return clienteService.buscar(termo, apenasAtivos, pagina).map(ClienteModel::getNome).getContent();
    }

    @Test
    @DisplayName("Busca por nome e e-mail sem diferenciar maiúsculas")
    void buscaPorNomeEEmail() {
        assertEquals(List.of("João Silva"), nomes("JOÃO", true));
        assertEquals(List.of("Maria 100% Fiel"), nomes("maria_busca", true));
    }

    @Test
    @DisplayName("Busca por dígitos do telefone ignora parênteses, espaços, hífen, ponto e +")
    void buscaPorTelefoneFormatado() {
        assertEquals(List.of("João Silva"), nomes("999991234", true));
        assertEquals(List.of("Maria 100% Fiel"), nomes("98888-7777", true));
    }

    @Test
    @DisplayName("Curingas do LIKE (% e _) no termo são tratados como texto literal")
    void curingasSaoEscapados() {
        assertEquals(List.of("Maria 100% Fiel"), nomes("100%", true));
        // "_" literal: não pode casar "joao.busca" (o "." no lugar do "_")
        assertEquals(List.of("Maria 100% Fiel"), nomes("a_b", true));
    }

    @Test
    @DisplayName("Inativos só aparecem com apenasAtivos=false")
    void filtraInativos() {
        assertEquals(List.of(), nomes("Pedro", true));
        assertEquals(List.of("Pedro Inativo"), nomes("Pedro", false));
    }
}
