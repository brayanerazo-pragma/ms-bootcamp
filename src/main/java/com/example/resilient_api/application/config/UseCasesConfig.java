package com.example.resilient_api.application.config;

import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.domain.spi.CapacityGateway;
import com.example.resilient_api.domain.spi.ReportGateway;
import com.example.resilient_api.domain.spi.ReportOutboxPort;
import com.example.resilient_api.domain.usecase.BootcampUseCase;
import com.example.resilient_api.domain.usecase.ReportDeliveryUseCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class UseCasesConfig {
    @Bean
    public BootcampUseCase bootcampUseCase(BootcampPersistencePort bootcampPersistencePort,
                                           CapacityGateway capacityGateway) {
        return new BootcampUseCase(bootcampPersistencePort, Clock.systemUTC(), capacityGateway);
    }

    @Bean
    public ReportDeliveryUseCase reportDeliveryUseCase(ReportOutboxPort reportOutboxPort, ReportGateway reportGateway) {
        return new ReportDeliveryUseCase(reportOutboxPort, reportGateway);
    }
}
