package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PageableSortValidator;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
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

import java.util.Set;

@RestController
@RequestMapping("/api/barbeiros")
@RequiredArgsConstructor
public class BarbeiroController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "nome", "ativo");

    private final BarbeiroService barbeiroService;
    private final BarbeiroMapper barbeiroMapper;

    @GetMapping
    public ResponseEntity<Page<BarbeiroPublicoResponseDTO>> listar(
            @RequestParam(defaultValue = "true") boolean apenasAtivos,
            @PageableDefault(size = 10) Pageable pageable,
            @AuthenticationPrincipal UserDetails userDetails) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        boolean filtrarAtivos = apenasAtivos || !SecurityUtils.isGestor(userDetails);
        Page<BarbeiroModel> barbeiros = filtrarAtivos
                ? barbeiroService.listarAtivos(pageable)
                : barbeiroService.listarTodos(pageable);
        return ResponseEntity.ok(barbeiros.map(barbeiroMapper::toPublicoResponseDTO));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BarbeiroPublicoResponseDTO> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        BarbeiroModel barbeiro = barbeiroService.buscarPorId(id)
                .filter(b -> Boolean.TRUE.equals(b.getAtivo()) || SecurityUtils.isGestor(userDetails))
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + id));
        return ResponseEntity.ok(barbeiroMapper.toPublicoResponseDTO(barbeiro));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<BarbeiroResponseDTO> atualizar(@PathVariable Long id, @RequestBody @Valid BarbeiroDTO dto) {
        BarbeiroModel model = barbeiroService.atualizar(id, dto);
        return ResponseEntity.ok(barbeiroMapper.toResponseDTO(model));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO> excluir(@PathVariable Long id) {
        // 200 com a lista de agendamentos cancelados em cascata (o Gestor precisa avisar os clientes)
        return ResponseEntity.ok(barbeiroService.excluir(id));
    }
}
