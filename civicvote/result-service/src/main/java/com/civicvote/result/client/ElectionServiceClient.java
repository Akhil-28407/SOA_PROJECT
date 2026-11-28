package com.civicvote.result.client;

import com.civicvote.result.client.dto.CandidateDto;
import com.civicvote.result.client.dto.ElectionStatusDto;
import com.civicvote.result.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/** Eureka-discovered, load-balanced, circuit-breaker-protected client for the Election Service. */
@FeignClient(name = "ELECTION-SERVICE", fallbackFactory = ElectionServiceClientFallbackFactory.class)
public interface ElectionServiceClient {

    @GetMapping("/elections/{id}/candidates")
    ApiResponse<List<CandidateDto>> getCandidates(@PathVariable("id") Long id);

    @GetMapping("/elections/{id}/status")
    ApiResponse<ElectionStatusDto> getElectionStatus(@PathVariable("id") Long id);
}
