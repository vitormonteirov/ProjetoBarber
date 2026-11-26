package dev.vitor.barbearia.ProjetoBarber.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO;

@Configuration
@EnableScheduling
@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)
public class TimeConfig {

    public static final ZoneId ZONE_BRASILIA = ZoneId.of("America/Sao_Paulo");

    @PostConstruct
    void configurarTimeZonePadrao() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZONE_BRASILIA));
    }

    @Bean
    public Clock appClock() {
        return Clock.system(ZONE_BRASILIA);
    }
}
