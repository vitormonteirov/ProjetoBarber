package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PageableSortValidator;
import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/barbeiro/bloqueios")
@RequiredArgsConstructor
public class BarbeiroAgendaController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "dataHoraInicio", "dataHoraFim", "motivo");

    private final BloqueioAgendaService bloqueioAgendaService;

    @GetMapping
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<Page<BloqueioAgendaResponseDTO>> listarBloqueios(
            @AuthenticationPrincipal UserDetails userDetails,
            @PageableDefault(size = 20, sort = "dataHoraInicio", direction = Sort.Direction.ASC) Pageable pageable) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        return ResponseEntity.ok(
                bloqueioAgendaService.listarBloqueiosAtivos(
                                userDetails.getUsername(),
                                SecurityUtils.isGestor(userDetails),
                                pageable)
                        .map(BloqueioAgendaResponseDTO::from));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<BloqueioAgendaResponseDTO> criarBloqueio(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid BloqueioAgendaDTO dto) {
        BloqueioAgendaModel salvo = bloqueioAgendaService.criarBloqueio(
                dto, userDetails.getUsername(), SecurityUtils.isGestor(userDetails));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(BloqueioAgendaResponseDTO.from(salvo));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<Void> removerBloqueio(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        bloqueioAgendaService.removerBloqueio(id, userDetails.getUsername(), SecurityUtils.isGestor(userDetails));
        return ResponseEntity.noContent().build();
    }
}
