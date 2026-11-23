package dev.vitor.barbearia.ProjetoBarber.barbeiro;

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

@RestController
@RequestMapping("/api/barbeiros")
@RequiredArgsConstructor
public class BarbeiroController {

    private final BarbeiroService barbeiroService;
    private final BarbeiroMapper barbeiroMapper;

    @GetMapping
    public ResponseEntity<Page<BarbeiroPublicoResponseDTO>> listar(
            @RequestParam(defaultValue = "true") boolean apenasAtivos,
            @PageableDefault(size = 10) Pageable pageable,
            @AuthenticationPrincipal UserDetails userDetails) {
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
        return barbeiroService.buscarPorId(id)
                .filter(b -> Boolean.TRUE.equals(b.getAtivo()) || SecurityUtils.isGestor(userDetails))
                .map(barbeiroMapper::toPublicoResponseDTO)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<BarbeiroResponseDTO> atualizar(@PathVariable Long id, @RequestBody @Valid BarbeiroDTO dto) {
        BarbeiroModel model = barbeiroService.atualizar(id, dto);
        return ResponseEntity.ok(barbeiroMapper.toResponseDTO(model));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        barbeiroService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
