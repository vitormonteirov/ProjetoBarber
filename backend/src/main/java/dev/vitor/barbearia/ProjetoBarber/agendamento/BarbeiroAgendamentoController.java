package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PageableSortValidator;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoModel;
import dev.vitor.barbearia.ProjetoBarber.historico.AtendimentoHistoricoResponseDTO;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/barbeiro")
@RequiredArgsConstructor
public class BarbeiroAgendamentoController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "dataHora", "dataHoraFim", "status", "preco");

    private final AgendamentoService agendamentoService;
    private final AgendamentoMapper agendamentoMapper;

    /**
     * Agenda do barbeiro logado, filtrada por período (datas inclusivas, ISO yyyy-MM-dd) e status
     * opcional, em ordem cronológica. Sem {@code de}/{@code ate}, usa de 7 dias atrás até 60 dias à
     * frente (máximo de 120 dias por consulta).
     */
    @GetMapping("/minha-agenda")
    @PreAuthorize("hasRole('BARBEIRO')")
    public ResponseEntity<Page<AgendamentoResponseDTO>> minhaAgenda(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) StatusAgendamento status,
            @PageableDefault(size = 20) Pageable pageable) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        return ResponseEntity.ok(agendamentoService.listarAgendaBarbeiroNoPeriodoDTO(
                userDetails.getUsername(), de, ate, status, pageable));
    }

    @PatchMapping("/agendamentos/{id}/alterar-horario")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<AgendamentoResponseDTO> alterarHorario(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid AlterarHorarioDTO dto) {
        AgendamentoModel atualizado = agendamentoService.alterarHorarioPeloBarbeiroOuGestor(
                id, userDetails.getUsername(), SecurityUtils.isGestor(userDetails), dto);
        return ResponseEntity.ok(agendamentoMapper.toResponseDTO(atualizado));
    }

    @PatchMapping("/agendamentos/{id}/cancelar")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<AgendamentoResponseDTO> cancelarAgendamento(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid CancelarAgendamentoBarbeiroDTO dto) {
        AgendamentoModel cancelado = agendamentoService.cancelarPeloBarbeiroOuGestor(
                id, userDetails.getUsername(), SecurityUtils.isGestor(userDetails), dto);
        return ResponseEntity.ok(agendamentoMapper.toResponseDTO(cancelado));
    }

    @PatchMapping("/agendamentos/{id}/concluir")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<AtendimentoHistoricoResponseDTO> concluirAtendimento(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid ConcluirAtendimentoDTO dto) {
        AtendimentoHistoricoModel historico = agendamentoService.concluirAtendimento(
                id, userDetails.getUsername(), SecurityUtils.isGestor(userDetails), dto);
        return ResponseEntity.ok(AtendimentoHistoricoResponseDTO.from(historico));
    }

    @PatchMapping("/agendamentos/{id}/nao-compareceu")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<AgendamentoResponseDTO> marcarNaoCompareceu(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody(required = false) @Valid NaoCompareceuDTO dto) {
        String observacao = dto != null ? dto.observacao() : null;
        AgendamentoModel model = agendamentoService.marcarNaoCompareceu(
                id, userDetails.getUsername(), SecurityUtils.isGestor(userDetails), observacao);
        return ResponseEntity.ok(agendamentoMapper.toResponseDTO(model));
    }
}
