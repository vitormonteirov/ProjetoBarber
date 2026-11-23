package dev.vitor.barbearia.ProjetoBarber.servico;

import dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/servicos")
@RequiredArgsConstructor
public class ServicoController {

    private final ServicoService servicoService;
    private final ServicoMapper servicoMapper;

    @GetMapping
    public ResponseEntity<Page<ServicoResponseDTO>> listar(
            @RequestParam(defaultValue = "true") boolean apenasAtivos,
            @PageableDefault(size = 10) Pageable pageable,
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean filtrarAtivos = apenasAtivos || !SecurityUtils.isGestor(userDetails);
        Page<ServicoModel> servicos = filtrarAtivos
                ? servicoService.listarAtivos(pageable)
                : servicoService.listarTodos(pageable);
        return ResponseEntity.ok(servicos.map(servicoMapper::toResponseDTO));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ServicoResponseDTO> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        return servicoService.buscarPorId(id)
                .filter(s -> Boolean.TRUE.equals(s.getAtivo()) || SecurityUtils.isGestor(userDetails))
                .map(servicoMapper::toResponseDTO)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<ServicoResponseDTO> criar(@RequestBody @Valid ServicoDTO dto) {
        ServicoModel model = servicoService.criar(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(servicoMapper.toResponseDTO(model));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<ServicoResponseDTO> atualizar(@PathVariable Long id, @RequestBody @Valid ServicoDTO dto) {
        ServicoModel model = servicoService.atualizar(id, dto);
        return ResponseEntity.ok(servicoMapper.toResponseDTO(model));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        servicoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
