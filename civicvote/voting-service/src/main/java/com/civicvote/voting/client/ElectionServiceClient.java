package com.civicvote.voting.client;

import com.civicvote.voting.client.dto.CandidateDto;
import com.civicvote.voting.client.dto.ElectionStatusDto;
import com.civicvote.voting.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * Declarative REST client for the Election Service.
 * name = Eureka service id -> the URL is resolved through service discovery + client-side load
 * balancing (no hard-coded host/port). Each call is protected by a Resilience4j circuit breaker;
 * when the call fails or the circuit is open, {@link ElectionServiceClientFallbackFactory} is used.
 */
@FeignClient(name = "ELECTION-SERVICE", fallbackFactory = ElectionServiceClientFallbackFactory.class)
public interface ElectionServiceClient {

    @GetMapping("/elections/{id}/status")
    ApiResponse<ElectionStatusDto> getElectionStatus(@PathVariable("id") Long id);

    @GetMapping("/elections/{id}/candidates")
    ApiResponse<List<CandidateDto>> getCandidates(@PathVariable("id") Long id);
}
