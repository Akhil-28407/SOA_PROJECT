package com.civicvote.gateway.system;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.cloud.netflix.eureka.EurekaServiceInstance;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only system view for the dashboard (Rubric 1 — service discovery).
 *
 * GET /system/services: asks Eureka (via the ReactiveDiscoveryClient) which services and instances are
 * registered, then probes every instance's /actuator/health in parallel and reports the
 * Eureka status, the health status, the database status and the response time.
 * A browser cannot call each service port itself (different origins), so the gateway aggregates it.
 */
@RestController
@RequestMapping("/system")
public class SystemStatusController {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() {};

    private final ReactiveDiscoveryClient discoveryClient;
    private final WebClient webClient = WebClient.builder().build();

    public SystemStatusController(ReactiveDiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @GetMapping("/services")
    public Mono<Map<String, Object>> services() {
        return discoveryClient.getServices()
                .flatMap(serviceId -> discoveryClient.getInstances(serviceId)
                        .flatMap(this::probe)
                        .collectList()
                        .map(instances -> {
                            Map<String, Object> service = new LinkedHashMap<>();
                            service.put("serviceId", serviceId.toUpperCase());
                            service.put("instances", instances);
                            return service;
                        }))
                .collectSortedList(Comparator.comparing(s -> (String) s.get("serviceId")))
                .map(this::envelope);
    }

    private Mono<Map<String, Object>> probe(ServiceInstance instance) {
        long start = System.nanoTime();
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("instanceId", instance.getInstanceId());
        info.put("host", instance.getHost());
        info.put("port", instance.getPort());
        info.put("eurekaStatus", instance instanceof EurekaServiceInstance eureka
                ? eureka.getInstanceInfo().getStatus().name() : "UNKNOWN");

        return webClient.get().uri(instance.getUri() + "/actuator/health")
                .exchangeToMono(response -> response.bodyToMono(MAP).defaultIfEmpty(Map.of()))
                .timeout(Duration.ofSeconds(2))
                .map(body -> {
                    info.put("health", String.valueOf(body.getOrDefault("status", "UNKNOWN")));
                    info.put("db", componentStatus(body, "db"));
                    info.put("latencyMs", (System.nanoTime() - start) / 1_000_000);
                    return info;
                })
                .onErrorResume(e -> {
                    info.put("health", "UNREACHABLE");
                    info.put("db", null);
                    info.put("latencyMs", null);
                    return Mono.just(info);
                });
    }

    @SuppressWarnings("unchecked")
    private static String componentStatus(Map<String, Object> health, String component) {
        Object components = health.get("components");
        if (components instanceof Map<?, ?> map && map.get(component) instanceof Map<?, ?> c) {
            return String.valueOf(((Map<String, Object>) c).get("status"));
        }
        return null;
    }

    private Map<String, Object> envelope(List<Map<String, Object>> services) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("status", 200);
        body.put("message", "Services registered in Eureka with live health");
        body.put("data", services);
        body.put("timestamp", Instant.now().toString());
        return body;
    }
}
