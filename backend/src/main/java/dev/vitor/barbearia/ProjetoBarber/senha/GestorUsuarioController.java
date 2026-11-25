package dev.vitor.barbearia.ProjetoBarber.senha;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/gestor/usuarios")
@RequiredArgsConstructor
@PreAuthorize("hasRole('GESTOR')")
public class GestorUsuarioController {

    private final RedefinicaoSenhaService redefinicaoSenhaService;

    /**
     * Gera um link de redefinição de senha (válido por 24 h, uso único) para o Gestor enviar ao
     * cliente ou barbeiro por WhatsApp/balcão. Não funciona para contas de Gestor.
     */
    @PostMapping("/link-redefinicao-senha")
    public ResponseEntity<LinkRedefinicaoResponseDTO> gerarLinkRedefinicao(@RequestBody @Valid GerarLinkRedefinicaoDTO dto) {
        return ResponseEntity.ok(redefinicaoSenhaService.gerarLinkPeloGestor(dto.email()));
    }
}
