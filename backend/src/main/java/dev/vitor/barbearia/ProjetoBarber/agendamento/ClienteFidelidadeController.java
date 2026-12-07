package dev.vitor.barbearia.ProjetoBarber.agendamento;

import dev.vitor.barbearia.ProjetoBarber.fidelidade.FidelidadeClienteDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clientes")
@RequiredArgsConstructor
public class ClienteFidelidadeController {

    private final AgendamentoService agendamentoService;

    @GetMapping("/me/fidelidade")
    @PreAuthorize("hasAnyRole('CLIENTE', 'GESTOR')")
    public ResponseEntity<FidelidadeClienteDTO> minhaFidelidade(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        return ResponseEntity.ok(agendamentoService.obterFidelidadePorEmail(userDetails.getUsername()));
    }

    @GetMapping("/me/exportar")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<DadosTitularLgpdDTO> exportarMeusDados(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new AccessDeniedException("Usuário não autenticado.");
        }
        return ResponseEntity.ok(agendamentoService.exportarDadosTitularLgpd(userDetails.getUsername()));
    }
}
