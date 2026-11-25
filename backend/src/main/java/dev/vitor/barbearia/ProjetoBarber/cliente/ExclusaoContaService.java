package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoModel;
import dev.vitor.barbearia.ProjetoBarber.agendamento.AgendamentoRepository;
import dev.vitor.barbearia.ProjetoBarber.agendamento.StatusAgendamento;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoRepository;
import dev.vitor.barbearia.ProjetoBarber.usuario.Role;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioModel;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Autoexclusão de conta pelo próprio titular (LGPD art. 18, VI; App Store 5.1.1(v); Google Play).
 *
 * <p>Os dados pessoais são <b>anonimizados</b> em vez de apagados fisicamente: agendamentos passados e
 * o histórico financeiro da barbearia continuam íntegros (LGPD art. 16, II — obrigação legal/fiscal),
 * porém sem nenhum dado que identifique o titular.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExclusaoContaService {

    public static final String NOME_ANONIMO = "Cliente removido";
    static final String DOMINIO_ANONIMO = "@anonimizado.invalid";
    static final String NOTA_CANCELAMENTO = "Cancelado automaticamente: o cliente excluiu a conta.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final AtendimentoHistoricoRepository atendimentoHistoricoRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Transactional
    public void excluirPropriaConta(String emailAutenticado, String senhaAtual) {
        String emailNormalizado = SecurityUtils.normalizeEmail(emailAutenticado);
        UsuarioModel usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));

        if (usuario.getRole() != Role.ROLE_CLIENTE) {
            throw new AccessDeniedException(
                    "Apenas contas de cliente podem ser excluídas pelo próprio titular. Contas da equipe são gerenciadas pelo Gestor.");
        }
        // Reautenticação: um token roubado não basta para destruir a conta de alguém
        if (senhaAtual == null || !passwordEncoder.matches(senhaAtual, usuario.getSenha())) {
            throw new BusinessRuleException("A senha informada está incorreta.");
        }

        Long usuarioId = usuario.getId();
        Long clienteId = clienteRepository.findByEmailIgnoreCase(emailNormalizado)
                .map(ClienteModel::getId)
                .orElse(null);

        if (clienteId != null) {
            // Operações em lote primeiro (limpam o contexto de persistência ao final)
            agendamentoRepository.limparNotasDoCliente(clienteId);
            atendimentoHistoricoRepository.anonimizarNomeCliente(clienteId, NOME_ANONIMO);
            cancelarAgendamentosFuturos(clienteId);
            anonimizarCliente(clienteId);
        }
        anonimizarUsuario(usuarioId);

        log.info("[LGPD] Conta de cliente anonimizada a pedido do titular (usuarioId={}, clienteId={}).",
                usuarioId, clienteId);
    }

    private void cancelarAgendamentosFuturos(Long clienteId) {
        List<AgendamentoModel> futuros = agendamentoRepository.findByClienteIdAndStatusAndDataHoraAfter(
                clienteId, StatusAgendamento.AGENDADO, LocalDateTime.now(clock));
        for (AgendamentoModel agendamento : futuros) {
            agendamento.setStatus(StatusAgendamento.CANCELADO);
            agendamento.setNotaAlteracao(NOTA_CANCELAMENTO);
        }
        agendamentoRepository.saveAll(futuros);
    }

    private void anonimizarCliente(Long clienteId) {
        clienteRepository.findById(clienteId).ifPresent(cliente -> {
            cliente.setNome(NOME_ANONIMO);
            cliente.setTelefone("");
            cliente.setEmail(null);
            cliente.setAtivo(false);
            clienteRepository.save(cliente);
        });
    }

    private void anonimizarUsuario(Long usuarioId) {
        UsuarioModel usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado."));
        usuario.setNome(NOME_ANONIMO);
        // E-mail é NOT NULL/UNIQUE: substitui por identificador aleatório não roteável, liberando o original para novo cadastro
        usuario.setEmail("excluido-" + UUID.randomUUID() + DOMINIO_ANONIMO);
        // Senha aleatória descartada: ninguém (nem o próprio titular) consegue mais autenticar
        usuario.setSenha(passwordEncoder.encode(senhaAleatoria()));
        usuario.setAtivo(false);
        // Revoga imediatamente todos os JWTs emitidos (web e mobile)
        usuario.incrementarTokenVersion();
        usuarioRepository.save(usuario);
    }

    private static String senhaAleatoria() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).substring(0, 64);
    }
}
