package com.example.resilient_api.infrastructure.entrypoints;

import com.example.resilient_api.infrastructure.entrypoints.handler.BootcampHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.DELETE;
import static org.springframework.web.reactive.function.server.RequestPredicates.POST;
import static org.springframework.web.reactive.function.server.RequestPredicates.GET;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration
public class RouterRest {
    @Bean
    public RouterFunction<ServerResponse> routerFunction(BootcampHandler bootcampHandler) {
        return route(POST("/bootcamps"), bootcampHandler::register)
                .andRoute(GET("/bootcamps"), bootcampHandler::list)
                .andRoute(GET("/bootcamps/{id}"), bootcampHandler::findById)
                .andRoute(DELETE("/bootcamps/{id}"), bootcampHandler::delete);
    }
}
