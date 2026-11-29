package com.civicvote.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.web.server.WebFilter;

@SpringBootApplication
@EnableDiscoveryClient
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }

    /**
     * Serves the React single-page app: browser navigation to a frontend route ("/", "/login",
     * "/register", "/app/...") is answered with index.html and React Router renders the page.
     * API paths (/auth, /elections, /votes, ...) never match, so routing to services is unaffected.
     */
    @Bean
    public WebFilter spaFallbackFilter() {
        return (exchange, chain) -> {
            String path = exchange.getRequest().getURI().getPath();
            boolean spaRoute = path.equals("/") || path.equals("/login") || path.equals("/register")
                    || path.equals("/app") || path.startsWith("/app/");
            if (spaRoute && HttpMethod.GET.equals(exchange.getRequest().getMethod()) && !path.contains(".")) {
                return chain.filter(exchange.mutate()
                        .request(exchange.getRequest().mutate().path("/index.html").build())
                        .build());
            }
            return chain.filter(exchange);
        };
    }
}

