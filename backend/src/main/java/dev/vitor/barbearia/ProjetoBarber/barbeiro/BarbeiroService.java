package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.exceptions.BusinessRuleException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ConflictException;
import dev.vitor.barbearia.ProjetoBarber.exceptions.ResourceNotFoundException;
import dev.vitor.barbearia.ProjetoBarber.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.Optional;

@Service
public class BarbeiroService {

    private final BarbeiroRepository barbeiroRepository;
    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public BarbeiroService(
            BarbeiroRepository barbeiroRepository,
            UsuarioRepository usuarioRepository,
            ApplicationEventPublisher eventPublisher) {
        this.barbeiroRepository = barbeiroRepository;
        this.usuarioRepository = usuarioRepository;
        this.eventPublisher = eventPublisher;
    }

    public BarbeiroService(BarbeiroRepository barbeiroRepository, UsuarioRepository usuarioRepository) {
        this(barbeiroRepository, usuarioRepository, null);
    }

    @Transactional(readOnly = true)
    public Page<BarbeiroModel> listarAtivos(Pageable pageable) {
        return barbeiroRepository.findByAtivoTrue(pageable);
    }

    @Transactional(readOnly = true)
    public Page<BarbeiroModel> listarTodos(Pageable pageable) {
        return barbeiroRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Optional<BarbeiroModel> buscarPorId(Long id) {
        return barbeiroRepository.findById(id);
    }

    @Transactional
    public Optional<BarbeiroModel> buscarPorIdComLock(Long id) {
        return barbeiroRepository.findByIdWithLock(id);
    }

    @Transactional
    public BarbeiroModel criar(BarbeiroDTO dto) {
        LocalTime inicioExp = dto.horarioInicioExpediente() != null
                ? dto.horarioInicioExpediente()
                : BarbeiroModel.EXPEDIENTE_INICIO_PADRAO;
        LocalTime fimExp = dto.horarioFimExpediente() != null
                ? dto.horarioFimExpediente()
                : BarbeiroModel.EXPEDIENTE_FIM_PADRAO;

        LocalTime inicioPausa = dto.horarioInicioPausa();
        LocalTime fimPausa = dto.horarioFimPausa();

        validarExpedienteEPausa(inicioExp, fimExp, inicioPausa, fimPausa);

        String emailNormalizado = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(dto.email());
        if (emailNormalizado != null && barbeiroRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Já existe um barbeiro cadastrado com este e-mail.");
        }

        BarbeiroModel barbeiro = BarbeiroModel.builder()
                .nome(dto.nome().trim())
                .email(emailNormalizado)
                .telefone(dto.telefone().trim())
                .ativo(true)
                .horarioInicioExpediente(inicioExp)
                .horarioFimExpediente(fimExp)
                .horarioInicioPausa(inicioPausa)
                .horarioFimPausa(fimPausa)
                .build();
        return barbeiroRepository.save(barbeiro);
    }

    @Transactional
    public BarbeiroModel atualizar(Long id, BarbeiroDTO dto) {
        return barbeiroRepository.findById(id).map(barbeiro -> {
            LocalTime inicioExp = dto.horarioInicioExpediente() != null
                    ? dto.horarioInicioExpediente()
                    : (barbeiro.getHorarioInicioExpediente() != null ? barbeiro.getHorarioInicioExpediente() : BarbeiroModel.EXPEDIENTE_INICIO_PADRAO);
            LocalTime fimExp = dto.horarioFimExpediente() != null
                    ? dto.horarioFimExpediente()
                    : (barbeiro.getHorarioFimExpediente() != null ? barbeiro.getHorarioFimExpediente() : BarbeiroModel.EXPEDIENTE_FIM_PADRAO);

            validarExpedienteEPausa(inicioExp, fimExp, dto.horarioInicioPausa(), dto.horarioFimPausa());

            String emailAnterior = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(barbeiro.getEmail());
            String emailNovo = dev.vitor.barbearia.ProjetoBarber.usuario.SecurityUtils.normalizeEmail(dto.email());
            boolean trocouEmail = emailAnterior == null
                    ? emailNovo != null
                    : !emailAnterior.equalsIgnoreCase(emailNovo);
            if (trocouEmail && emailNovo != null) {
                if (barbeiroRepository.existsByEmailIgnoreCase(emailNovo)
                        || usuarioRepository.existsByEmailIgnoreCase(emailNovo)) {
                    throw new ConflictException("Este e-mail já está em uso por outro profissional ou usuário.");
                }
            }

            String nomeNormalizado = dto.nome().trim();
            barbeiro.setNome(nomeNormalizado);
            barbeiro.setEmail(emailNovo);
            barbeiro.setTelefone(dto.telefone().trim());
            barbeiro.setHorarioInicioExpediente(inicioExp);
            barbeiro.setHorarioFimExpediente(fimExp);
            barbeiro.setHorarioInicioPausa(dto.horarioInicioPausa());
            barbeiro.setHorarioFimPausa(dto.horarioFimPausa());
            BarbeiroModel salvo = barbeiroRepository.save(barbeiro);

            if (emailAnterior != null) {
                usuarioRepository.findByEmailIgnoreCase(emailAnterior).ifPresent(usuario -> {
                    boolean alterouUsuario = false;
                    if (!nomeNormalizado.equals(usuario.getNome())) {
                        usuario.setNome(nomeNormalizado);
                        alterouUsuario = true;
                    }
                    if (trocouEmail && emailNovo != null) {
                        usuario.setEmail(emailNovo);
                        usuario.incrementarTokenVersion();
                        alterouUsuario = true;
                    }
                    if (alterouUsuario) {
                        usuarioRepository.save(usuario);
                    }
                });
            }
            return salvo;
        }).orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + id));
    }

    @Transactional
    public BarbeiroModel atualizarExpediente(
            Long id,
            LocalTime horarioInicioExpediente,
            LocalTime horarioFimExpediente,
            LocalTime horarioInicioPausa,
            LocalTime horarioFimPausa) {
        BarbeiroModel barbeiro = barbeiroRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + id));

        LocalTime inicioExp = horarioInicioExpediente != null
                ? horarioInicioExpediente
                : (barbeiro.getHorarioInicioExpediente() != null ? barbeiro.getHorarioInicioExpediente() : BarbeiroModel.EXPEDIENTE_INICIO_PADRAO);
        LocalTime fimExp = horarioFimExpediente != null
                ? horarioFimExpediente
                : (barbeiro.getHorarioFimExpediente() != null ? barbeiro.getHorarioFimExpediente() : BarbeiroModel.EXPEDIENTE_FIM_PADRAO);

        validarExpedienteEPausa(inicioExp, fimExp, horarioInicioPausa, horarioFimPausa);

        barbeiro.setHorarioInicioExpediente(inicioExp);
        barbeiro.setHorarioFimExpediente(fimExp);
        barbeiro.setHorarioInicioPausa(horarioInicioPausa);
        barbeiro.setHorarioFimPausa(horarioFimPausa);
        return barbeiroRepository.save(barbeiro);
    }

    public void validarExpedienteEPausa(
            LocalTime inicioExpediente,
            LocalTime fimExpediente,
            LocalTime inicioPausa,
            LocalTime fimPausa) {
        if (inicioExpediente == null || fimExpediente == null || !inicioExpediente.isBefore(fimExpediente)) {
            throw new BusinessRuleException("O horário de início do expediente deve ser anterior ao horário de término.");
        }
        if ((inicioPausa == null) != (fimPausa == null)) {
            throw new BusinessRuleException("Para configurar intervalo de pausa/almoço, informe tanto o início quanto o fim da pausa.");
        }
        if (inicioPausa != null) {
            if (!inicioPausa.isBefore(fimPausa)) {
                throw new BusinessRuleException("O início da pausa deve ser anterior ao fim da pausa.");
            }
            if (inicioPausa.isBefore(inicioExpediente) || fimPausa.isAfter(fimExpediente)) {
                throw new BusinessRuleException("O intervalo de pausa deve estar contido dentro do horário de expediente do barbeiro.");
            }
        }
    }

    /**
     * Desativa o barbeiro (e sua conta de acesso). Agendamentos futuros são cancelados em cascata pelo
     * listener do evento; o retorno lista esses agendamentos para o Gestor avisar cada cliente.
     */
    @Transactional
    public dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO excluir(Long id) {
        // Mesmo lock que agendar()/remarcar/bloquear usam: sem ele, uma reserva criada em paralelo
        // (que viu o barbeiro ainda ativo) podia ser gravada depois que o listener de desativação já
        // tinha listado os agendamentos futuros, sobrando um agendamento órfão na agenda desativada.
        BarbeiroModel barbeiro = barbeiroRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + id));
        barbeiro.setAtivo(false);
        barbeiroRepository.save(barbeiro);

        if (barbeiro.getEmail() != null) {
            usuarioRepository.findByEmailIgnoreCase(barbeiro.getEmail()).ifPresent(usuario -> {
                usuario.setAtivo(false);
                usuario.incrementarTokenVersion();
                usuarioRepository.save(usuario);
            });
        }

        BarbeiroDesativadoEvent evento = new BarbeiroDesativadoEvent(barbeiro.getId(), barbeiro.getNome());
        if (eventPublisher != null) {
            eventPublisher.publishEvent(evento);
        }
        return dev.vitor.barbearia.ProjetoBarber.notificacao.DesativacaoResultadoDTO.de(evento.cancelados());
    }

    @Transactional
    public BarbeiroModel atualizarPercentualComissao(Long id, java.math.BigDecimal percentualComissao) {
        BarbeiroModel barbeiro = barbeiroRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Barbeiro não encontrado com ID: " + id));
        barbeiro.setPercentualComissao(percentualComissao.setScale(2, java.math.RoundingMode.HALF_UP));
        return barbeiroRepository.save(barbeiro);
    }
}
