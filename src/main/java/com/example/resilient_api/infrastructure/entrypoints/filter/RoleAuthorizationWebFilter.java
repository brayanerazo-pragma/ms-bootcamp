package com.example.resilient_api.infrastructure.entrypoints.filter;

import com.example.resilient_api.domain.exceptions.BusinessException;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class RoleAuthorizationWebFilter implements WebFilter {
    private final List<RouteRoleRule> rules;

    public RoleAuthorizationWebFilter(List<RouteRoleRule> rules) {
        this.rules = List.copyOf(rules);
    }

    @Override
    @NonNull
    public Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull WebFilterChain chain) {
        List<String> roles = exchange.getRequest().getHeaders().get("X-Role");
        for (RouteRoleRule rule : rules) {
            if (rule.matches(exchange.getRequest())
                    && (roles == null || roles.size() != 1 || !rule.allowedRoles().contains(roles.get(0)))) {
                return Mono.error(new BusinessException(rule.denialMessage()));
            }
        }
        return chain.filter(exchange);
    }
}
