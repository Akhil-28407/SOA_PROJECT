package com.civicvote.voting.client;

import com.civicvote.voting.dto.ApiResponse;
import com.civicvote.voting.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * If the tally cannot be recorded we throw 503. Because castVote() is @Transactional, this
 * exception ROLLS BACK the vote insert — a vote is never stored without being counted.
 */
@Component
public class ResultServiceClientFallbackFactory implements FallbackFactory<ResultServiceClient> {

    private static final Logger log = LoggerFactory.getLogger(ResultServiceClientFallbackFactory.class);

    @Override
    public ResultServiceClient create(Throwable cause) {
        return voteData -> {
            log.warn("Result Service unavailable, rolling back vote: {}", cause == null ? "unknown" : cause.toString());
            throw new ServiceUnavailableException(
                    "Result Service is currently unavailable. Your vote was NOT recorded — please retry shortly.");
        };
    }
}
