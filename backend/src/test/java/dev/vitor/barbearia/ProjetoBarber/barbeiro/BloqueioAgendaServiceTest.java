package dev.vitor.barbearia.ProjetoBarber.barbeiro;

import dev.vitor.barbearia.ProjetoBarber.ProjetoBarberApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BloqueioAgendaServiceTest {

    @Mock
    private BloqueioAgendaRepository bloqueioRepository;

    @Mock
    private BarbeiroRepository barbeiroRepository;

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-07-10T15:00:00Z"), ProjetoBarberApplication.ZONE_BRASILIA);
    private BloqueioAgendaService bloqueioAgendaService;

    @BeforeEach
    void setUp() {
        bloqueioAgendaService = new BloqueioAgendaService(bloqueioRepository, barbeiroRepository, fixedClock);
    }

    @Test
    @DisplayName("criarBloqueio deve adquirir lock pessimista no barbeiro (findByIdWithLock) para evitar corrida com agendamentos")
    void criarBloqueioDeveAdquirirLockNoBarbeiro() {
        BarbeiroModel barbeiro = BarbeiroModel.builder()
                .id(7L)
                .nome("Marcos")
                .email("marcos@barber.com")
                .ativo(true)
                .build();

        BloqueioAgendaDTO dto = new BloqueioAgendaDTO(
                7L,
                LocalDateTime.of(2026, 7, 11, 10, 0),
                LocalDateTime.of(2026, 7, 11, 12, 0),
                "Folga médica"
        );

        when(barbeiroRepository.findByIdWithLock(7L)).thenReturn(Optional.of(barbeiro));
        when(bloqueioRepository.save(any(BloqueioAgendaModel.class))).thenAnswer(inv -> inv.getArgument(0));

        BloqueioAgendaModel salvo = bloqueioAgendaService.criarBloqueio(dto, "gestor@barber.com", true);

        assertEquals("Folga médica", salvo.getMotivo());
        verify(barbeiroRepository).findByIdWithLock(7L);
    }

    @Test
    @DisplayName("listarBloqueiosAtivos deve usar o início do dia conforme o Clock injetado e respeitar paginação")
    void listarBloqueiosAtivosDeveUsarClockInjetado() {
        LocalDateTime inicioEsperado = LocalDate.of(2026, 7, 10).atStartOfDay();
        var pageable = org.springframework.data.domain.PageRequest.of(0, 20);
        when(bloqueioRepository.findByDataHoraFimGreaterThanEqual(inicioEsperado, pageable))
                .thenReturn(org.springframework.data.domain.Page.empty(pageable));

        bloqueioAgendaService.listarBloqueiosAtivos("gestor@barber.com", true, pageable);

        verify(bloqueioRepository).findByDataHoraFimGreaterThanEqual(inicioEsperado, pageable);
    }
}
