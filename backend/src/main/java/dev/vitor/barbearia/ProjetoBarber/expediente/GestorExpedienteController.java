package dev.vitor.barbearia.ProjetoBarber.expediente;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Expediente semanal dos barbeiros e feriados da barbearia (exclusivo do Gestor). */
@RestController
@RequestMapping("/api/gestor")
@RequiredArgsConstructor
@PreAuthorize("hasRole('GESTOR')")
public class GestorExpedienteController {

    private final ExpedienteService expedienteService;

    @GetMapping("/barbeiros/{barbeiroId}/expediente-semanal")
    public ResponseEntity<List<ExpedienteDiaResponseDTO>> obterGradeSemanal(@PathVariable Long barbeiroId) {
        return ResponseEntity.ok(expedienteService.obterGradeSemanal(barbeiroId));
    }

    @PutMapping("/barbeiros/{barbeiroId}/expediente-semanal")
    public ResponseEntity<List<ExpedienteDiaResponseDTO>> salvarGradeSemanal(
            @PathVariable Long barbeiroId,
            @RequestBody @Valid ExpedienteSemanalDTO dto) {
        return ResponseEntity.ok(expedienteService.salvarGradeSemanal(barbeiroId, dto));
    }

    @GetMapping("/feriados")
    public ResponseEntity<List<FeriadoResponseDTO>> listarFeriados(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde) {
        return ResponseEntity.ok(expedienteService.listarFeriados(desde));
    }

    @PostMapping("/feriados")
    public ResponseEntity<FeriadoResponseDTO> criarFeriado(@RequestBody @Valid FeriadoDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expedienteService.criarFeriado(dto));
    }

    @DeleteMapping("/feriados/{id}")
    public ResponseEntity<Void> removerFeriado(@PathVariable Long id) {
        expedienteService.removerFeriado(id);
        return ResponseEntity.noContent().build();
    }
}
