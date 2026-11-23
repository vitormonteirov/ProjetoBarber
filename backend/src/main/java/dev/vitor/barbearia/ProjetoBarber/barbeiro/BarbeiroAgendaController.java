package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/barbeiro/bloqueios")
@RequiredArgsConstructor
public class BarbeiroAgendaController {

    private final BloqueioAgendaService bloqueioAgendaService;

    @GetMapping
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<List<BloqueioAgendaResponseDTO>> listarBloqueios(
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean isGestor = userDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_GESTOR"));
        return ResponseEntity.ok(
                bloqueioAgendaService.listarBloqueiosAtivos(userDetails.getUsername(), isGestor)
                        .stream()
                        .map(BloqueioAgendaResponseDTO::from)
                        .toList());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<BloqueioAgendaResponseDTO> criarBloqueio(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody @Valid BloqueioAgendaDTO dto) {
        boolean isGestor = userDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_GESTOR"));
        BloqueioAgendaModel salvo = bloqueioAgendaService.criarBloqueio(dto, userDetails.getUsername(), isGestor);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(BloqueioAgendaResponseDTO.from(salvo));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('BARBEIRO', 'GESTOR')")
    public ResponseEntity<Void> removerBloqueio(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean isGestor = userDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_GESTOR"));
        bloqueioAgendaService.removerBloqueio(id, userDetails.getUsername(), isGestor);
        return ResponseEntity.noContent().build();
    }
}
