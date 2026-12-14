package com.visagtrm;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ConfiguracionReloj {

    @Bean
    Clock reloj(@Value("${bot.zona}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}
