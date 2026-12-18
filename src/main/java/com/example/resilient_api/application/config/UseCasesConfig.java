package com.example.resilient_api.application.config;

import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.domain.spi.CapacityGateway;
import com.example.resilient_api.domain.spi.ReportGateway;
import com.example.resilient_api.domain.usecase.BootcampUseCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class UseCasesConfig {
    @Bean
    public BootcampUseCase bootcampUseCase(BootcampPersistencePort bootcampPersistencePort, CapacityGateway capacityGateway,
                                           ReportGateway reportGateway) {
        return new BootcampUseCase(bootcampPersistencePort, Clock.systemUTC(), capacityGateway, reportGateway);
    }
}
