package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.config.TimeConfig;
import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
public class BloqueioAgendaService {

    private final BloqueioAgendaRepository bloqueioRepository;
    private final BarbeiroRepository barbeiroRepository;
    private final Clock clock;
    private final ConflitoAgendaBarbeiroChecker conflitoAgendaChecker;

    @Autowired
    public BloqueioAgendaService(
            BloqueioAgendaRepository bloqueioRepository,
            BarbeiroRepository barbeiroRepository,
            Clock clock,
            ObjectProvider<ConflitoAgendaBarbeiroChecker> conflitoAgendaCheckerProvider) {
        this(bloqueioRepository, barbeiroRepository, clock,
                conflitoAgendaCheckerProvider != null ? conflitoAgendaCheckerProvider.getIfAvailable() : null);
    }

    public BloqueioAgendaService(
            BloqueioAgendaRepository bloqueioRepository,
            BarbeiroRepository barbeiroRepository,
            Clock clock,
            ConflitoAgendaBarbeiroChecker conflitoAgendaChecker) {
        this.bloqueioRepository = bloqueioRepository;
        this.barbeiroRepository = barbeiroRepository;
        this.clock = clock;
        this.conflitoAgendaChecker = conflitoAgendaChecker;
    }

    public BloqueioAgendaService(
            BloqueioAgendaRepository bloqueioRepository,
            BarbeiroRepository barbeiroRepository,
            Clock clock) {
        this(bloqueioRepository, barbeiroRepository, clock, (ConflitoAgendaBarbeiroChecker) null);
    }

    @Transactional
    public BloqueioAgendaModel criarBloqueio(BloqueioAgendaDTO dto, String emailSolicitante, boolean isGestor) {
        if (dto.dataHoraInicio() == null || dto.dataHoraFim() == null || !dto.dataHoraInicio().isBefore(dto.dataHoraFim())) {
            throw new BusinessRuleException("O início do bloqueio deve ser anterior ao horário de término.");
        }
        Clock effectiveClock = clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA);
        LocalDateTime agora = LocalDateTime.now(effectiveClock);
        if (!dto.dataHoraFim().isAfter(agora)) {
            throw new BusinessRuleException("Não é possível registrar um bloqueio totalmente no passado.");
        }

        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        BarbeiroModel barbeiro;
        if (isGestor && dto.barbeiroId() != null) {
            barbeiro = barbeiroRepository.findByIdWithLock(dto.barbeiroId())
                    .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + dto.barbeiroId()));
        } else {
            BarbeiroModel encontrado = barbeiroRepository.findByEmailIgnoreCase(emailNormalizado)
                    .orElseThrow(() -> new ResourceNotFoundException("Perfil de barbeiro não encontrado para o usuário autenticado."));
            barbeiro = barbeiroRepository.findByIdWithLock(encontrado.getId())
                    .orElse(encontrado);
        }

        if (!isGestor && (barbeiro.getEmail() == null || !barbeiro.getEmail().equalsIgnoreCase(emailNormalizado))) {
            throw new org.springframework.security.access.AccessDeniedException("Você só pode registrar bloqueios na sua própria agenda.");
        }

        if (bloqueioRepository.existsConflitoBloqueio(barbeiro.getId(), dto.dataHoraInicio(), dto.dataHoraFim())) {
            throw new ConflictException("Já existe um bloqueio de agenda sobreposto neste período.");
        }
        // Só conflita com o que ainda não terminou: um atendimento das 09:00 que ficou AGENDADO (não foi
        // concluído nem marcado como falta) não pode impedir o barbeiro de bloquear "o resto do dia" às 15:00.
        LocalDateTime inicioConflito = dto.dataHoraInicio().isAfter(agora) ? dto.dataHoraInicio() : agora;
        if (conflitoAgendaChecker != null
                && conflitoAgendaChecker.existeAgendamentoAtivoNoIntervalo(
                barbeiro.getId(), inicioConflito, dto.dataHoraFim())) {
            throw new ConflictException(
                    "Existem agendamentos marcados neste período. Remarque ou cancele os atendimentos antes de bloquear a agenda.");
        }

        String criadoPor = emailNormalizado != null ? emailNormalizado : emailSolicitante;
        if (criadoPor != null && criadoPor.length() > 150) {
            criadoPor = criadoPor.substring(0, 150);
        }

        BloqueioAgendaModel bloqueio = BloqueioAgendaModel.builder()
                .barbeiro(barbeiro)
                .dataHoraInicio(dto.dataHoraInicio())
                .dataHoraFim(dto.dataHoraFim())
                .motivo(dto.motivo().trim())
                .criadoPor(criadoPor)
                .build();

        return bloqueioRepository.save(bloqueio);
    }

    @Transactional(readOnly = true)
    public Page<BloqueioAgendaModel> listarBloqueiosAtivos(String emailSolicitante, boolean isGestor, Pageable pageable) {
        Clock effectiveClock = clock != null ? clock : Clock.system(TimeConfig.ZONE_BRASILIA);
        LocalDateTime inicioHoje = LocalDate.now(effectiveClock).atStartOfDay();
        if (isGestor) {
            return bloqueioRepository.findByDataHoraFimGreaterThanEqual(inicioHoje, pageable);
        }
        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(emailSolicitante);
        return bloqueioRepository.findByBarbeiroEmailIgnoreCaseAndDataHoraFimGreaterThanEqual(
                emailNormalizado != null ? emailNormalizado : emailSolicitante, inicioHoje, pageable);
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
