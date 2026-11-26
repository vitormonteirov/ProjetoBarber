package dev.vitor.barbearia.ProjetoBarber.cliente;

import dev.vitor.barbearia.ProjetoBarber.exceptions.PageableSortValidator;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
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

import java.util.Set;

@RestController
@RequestMapping("/api/clientes")
@RequiredArgsConstructor
public class ClienteController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "nome", "email", "ativo");

    private final ClienteService clienteService;
    private final ClienteMapper clienteMapper;

    @GetMapping
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<Page<ClienteResponseDTO>> listar(
            @RequestParam(defaultValue = "true") boolean apenasAtivos,
            @RequestParam(required = false) String busca,
            @PageableDefault(size = 10) Pageable pageable) {
        PageableSortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        Page<ClienteModel> clientes;
        if (busca != null && !busca.isBlank()) {
            clientes = clienteService.buscar(busca, apenasAtivos, pageable);
        } else {
            clientes = apenasAtivos
                    ? clienteService.listarAtivos(pageable)
                    : clienteService.listarTodos(pageable);
        }
        return ResponseEntity.ok(clientes.map(clienteMapper::toResponseDTO));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<ClienteResponseDTO> meuPerfil(@AuthenticationPrincipal UserDetails userDetails) {
        dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.requireAuthenticated(userDetails);
        ClienteModel cliente = clienteService.buscarPorEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException("Perfil de cliente não encontrado."));
        return ResponseEntity.ok(clienteMapper.toResponseDTO(cliente));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('GESTOR', 'CLIENTE')")
    public ResponseEntity<ClienteResponseDTO> buscarPorId(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        ClienteModel cliente = clienteService.buscarPorIdAutorizado(id, userDetails)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com ID: " + id));
        return ResponseEntity.ok(clienteMapper.toResponseDTO(cliente));
    }

    @PostMapping
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<ClienteResponseDTO> criar(@RequestBody @Valid ClienteDTO dto) {
        ClienteModel model = clienteService.criar(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(clienteMapper.toResponseDTO(model));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('GESTOR', 'CLIENTE')")
    public ResponseEntity<ClienteResponseDTO> atualizar(
            @PathVariable Long id,
            @RequestBody @Valid ClienteDTO dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        ClienteModel model = clienteService.atualizar(id, dto, userDetails);
        return ResponseEntity.ok(clienteMapper.toResponseDTO(model));
    }

    /**
     * Reativa um cliente desativado pelo Gestor. Recusa (409) cadastros anonimizados por autoexclusão
     * LGPD. Não restaura agendamentos cancelados nem sessões antigas.
     */
    @PatchMapping("/{id}/reativar")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<ClienteResponseDTO> reativar(@PathVariable Long id) {
        return ResponseEntity.ok(clienteMapper.toResponseDTO(clienteService.reativar(id)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('GESTOR')")
    public ResponseEntity<dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO> excluir(@PathVariable Long id) {
        // 200 com a lista de agendamentos cancelados em cascata (o Gestor precisa avisar o cliente)
        return ResponseEntity.ok(clienteService.excluir(id));
    }
}
