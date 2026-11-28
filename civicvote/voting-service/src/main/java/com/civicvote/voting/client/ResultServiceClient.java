package com.civicvote.voting.client;

import com.civicvote.voting.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

/**
 * Client for the Result Service's INTERNAL tally endpoint.
 * Sends only {electionId, candidateId} — never the voter's identity (ballot secrecy).
 * {@link ResultClientConfig} attaches the X-Internal-Api-Key header that authorises the call.
 */
@FeignClient(name = "RESULT-SERVICE",
        configuration = ResultClientConfig.class,
        fallbackFactory = ResultServiceClientFallbackFactory.class)
public interface ResultServiceClient {

    @PostMapping("/results/vote")
    ApiResponse<Map<String, Object>> recordVote(@RequestBody Map<String, Long> voteData);
}
