package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PageableSortValidator;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/agendamentos")
@RequiredArgsConstructor
public class AgendamentoController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "dataHora", "dataHoraFim", "status", "preco");

    private final AgendamentoService agendamentoService;
    private final AgendamentoMapper agendamentoMapper;

    @GetMapping
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<Page<AgendamentoResponseDTO>> listar(
            @RequestParam(required = false) StatusAgendamento status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @PageableDefault(size = 10) Pageable pageable) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        if (de != null || ate != null) {
            // Filtro por período aplicado no banco antes da paginação (datas inclusivas)
            return ResponseEntity.ok(agendamentoService.listarNoPeriodoDTO(de, ate, status, pageable));
        }
        Page<AgendamentoResponseDTO> agendamentos = status != null
                ? agendamentoService.listarPorStatusDTO(status, pageable)
                : agendamentoService.listarTodosDTO(pageable);
        return ResponseEntity.ok(agendamentos);
    }

    @GetMapping("/meus-agendamentos")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<Page<AgendamentoResponseDTO>> meusAgendamentos(
            @AuthenticationPrincipal UserDetails userDetails,
            @PageableDefault(size = 10) Pageable pageable) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        return ResponseEntity.ok(agendamentoService.listarPorClienteEmailDTO(userDetails.getUsername(), pageable));
    }

    @GetMapping("/disponibilidade")
    public ResponseEntity<List<LocalTime>> consultarDisponibilidade(
            @RequestParam Long barbeiroId,
            @RequestParam(required = false) Long servicoId,
            @RequestParam(required = false) List<Long> servicoIds,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        List<Long> ids = (servicoIds != null && !servicoIds.isEmpty())
                ? servicoIds
                : (servicoId != null ? List.of(servicoId) : List.of());
        List<LocalTime> horarios = agendamentoService.calcularHorariosDisponiveis(barbeiroId, ids, data);
        return ResponseEntity.ok(horarios);
    }

    /**
     * Cria um novo agendamento.
     * <p>Regra de negócio intencional (balcão colaborativo): {@code ROLE_BARBEIRO} e {@code ROLE_GESTOR}
     * podem criar reservas (cadastradas ou avulsas) na agenda de qualquer barbeiro ativo da barbearia;
     * {@code ROLE_CLIENTE} só pode agendar para a própria conta.</p>
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE', 'BARBEIRO', 'GESTOR')")
    public ResponseEntity<AgendamentoResponseDTO> agendar(
            @RequestBody @Valid AgendamentoDTO dto,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal UserDetails userDetails) {
        SecurityUtils.requireAuthenticated(userDetails);
        boolean podeAgendarSemConta = SecurityUtils.isBarbeiroOuGestor(userDetails);
        AgendamentoModel model = agendamentoService.agendar(
                dto, userDetails.getUsername(), podeAgendarSemConta, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(agendamentoMapper.toResponseDTO(model));
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('CLIENTE', 'GESTOR')")
    public ResponseEntity<AgendamentoResponseDTO> cancelar(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean isGestor = SecurityUtils.isGestor(userDetails);
        String emailSolicitante = userDetails != null ? userDetails.getUsername() : null;
        AgendamentoModel model = agendamentoService.cancelar(id, emailSolicitante, isGestor);
        return ResponseEntity.ok(agendamentoMapper.toResponseDTO(model));
    }
}
