package com.civicvote.result.client;

import com.civicvote.result.client.dto.CandidateDto;
import com.civicvote.result.client.dto.ElectionStatusDto;
import com.civicvote.result.dto.ApiResponse;
import com.civicvote.result.exception.ApiException;
import com.civicvote.result.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Two different degradation strategies:
 *  - candidate NAMES are cosmetic -> GRACEFUL DEGRADATION: return an empty list, results are still
 *    served with "Candidate #id" labels.
 *  - election STATUS decides who may see results -> FAIL CLOSED with 503.
 */
@Component
public class ElectionServiceClientFallbackFactory implements FallbackFactory<ElectionServiceClient> {

    private static final Logger log = LoggerFactory.getLogger(ElectionServiceClientFallbackFactory.class);

    @Override
    public ElectionServiceClient create(Throwable cause) {
        return new ElectionServiceClient() {
            @Override
            public ApiResponse<List<CandidateDto>> getCandidates(Long id) {
                log.warn("Election Service unavailable — serving results without candidate names: {}", String.valueOf(cause));
                return ApiResponse.ok("fallback", List.of());
            }

            @Override
            public ApiResponse<ElectionStatusDto> getElectionStatus(Long id) {
                for (Throwable t = cause; t != null; t = t.getCause()) {
                    if (t instanceof ApiException api && !(api instanceof ServiceUnavailableException)) {
                        throw api;
                    }
                }
                log.warn("Election Service unavailable: {}", String.valueOf(cause));
                throw new ServiceUnavailableException("Election Service is currently unavailable. Please retry shortly.");
            }
        };
    }
}
