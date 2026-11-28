package com.civicvote.voting.client;

import com.civicvote.voting.client.dto.CandidateDto;
import com.civicvote.voting.client.dto.ElectionStatusDto;
import com.civicvote.voting.dto.ApiResponse;
import com.civicvote.voting.exception.ApiException;
import com.civicvote.voting.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Fallback for Election Service calls.
 * - Business errors (e.g. 404 election not found) are re-thrown unchanged so the client sees them.
 * - Infrastructure failures (service down, timeout, circuit OPEN) become a clean 503.
 * Voting must FAIL CLOSED: if we cannot verify the election, the vote is rejected.
 */
@Component
public class ElectionServiceClientFallbackFactory implements FallbackFactory<ElectionServiceClient> {

    private static final Logger log = LoggerFactory.getLogger(ElectionServiceClientFallbackFactory.class);

    @Override
    public ElectionServiceClient create(Throwable cause) {
        return new ElectionServiceClient() {
            @Override
            public ApiResponse<ElectionStatusDto> getElectionStatus(Long id) {
                throw translate(cause);
            }

            @Override
            public ApiResponse<List<CandidateDto>> getCandidates(Long id) {
                throw translate(cause);
            }
        };
    }

    static RuntimeException translate(Throwable cause) {
        for (Throwable t = cause; t != null; t = t.getCause()) {
            if (t instanceof ApiException api && !(api instanceof ServiceUnavailableException)) {
                return api;
            }
        }
        log.warn("Election Service unavailable: {}", cause == null ? "unknown" : cause.toString());
        return new ServiceUnavailableException(
                "Election Service is currently unavailable. Your vote was NOT recorded — please retry shortly.");
    }
}
