package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BloqueioAgendaService {

    private final BloqueioAgendaRepository bloqueioRepository;
    private final BarbeiroRepository barbeiroRepository;

    @Transactional
    public BloqueioAgendaModel criarBloqueio(BloqueioAgendaDTO dto, String emailSolicitante, boolean isGestor) {
        if (dto.dataHoraInicio() == null || dto.dataHoraFim() == null || !dto.dataHoraInicio().isBefore(dto.dataHoraFim())) {
            throw new BusinessRuleException("O início do bloqueio deve ser anterior ao horário de término.");
        }

        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        BarbeiroModel barbeiro;
        if (isGestor && dto.barbeiroId() != null) {
            barbeiro = barbeiroRepository.findById(dto.barbeiroId())
                    .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + dto.barbeiroId()));
        } else {
            barbeiro = barbeiroRepository.findByEmailIgnoreCase(emailNormalizado)
                    .orElseThrow(() -> new ResourceNotFoundException("Perfil de barbeiro não encontrado para o usuário autenticado."));
        }

        if (!isGestor && (barbeiro.getEmail() == null || !barbeiro.getEmail().equalsIgnoreCase(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode registrar bloqueios na sua própria agenda.");
        }

        BloqueioAgendaModel bloqueio = BloqueioAgendaModel.builder()
                .barbeiro(barbeiro)
                .dataHoraInicio(dto.dataHoraInicio())
                .dataHoraFim(dto.dataHoraFim())
                .motivo(dto.motivo().trim())
                .criadoPor(emailNormalizado != null ? emailNormalizado : emailSolicitante)
                .build();

        return bloqueioRepository.save(bloqueio);
    }

    @Transactional(readOnly = true)
    public List<BloqueioAgendaModel> listarBloqueiosAtivos(String emailSolicitante, boolean isGestor) {
        LocalDateTime inicioHoje = LocalDate.now(dev.vitor.barbearia.ProjetoBarber.ProjetoBarberApplication.ZONE_BRASILIA).atStartOfDay();
        if (isGestor) {
            return bloqueioRepository.findByDataHoraFimGreaterThanEqualOrderByDataHoraInicioAsc(inicioHoje);
        }
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        return bloqueioRepository.findByBarbeiroEmailIgnoreCaseAndDataHoraFimGreaterThanEqualOrderByDataHoraInicioAsc(
                emailNormalizado != null ? emailNormalizado : emailSolicitante, inicioHoje);
    }

    @Transactional
    public void removerBloqueio(Long id, String emailSolicitante, boolean isGestor) {
        BloqueioAgendaModel bloqueio = bloqueioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bloqueio de agenda não encontrado com ID: " + id));

        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        if (!isGestor && (bloqueio.getBarbeiro().getEmail() == null
                || !bloqueio.getBarbeiro().getEmail().equalsIgnoreCase(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode remover bloqueios da sua própria agenda.");
        }

        bloqueioRepository.delete(bloqueio);
    }
}
