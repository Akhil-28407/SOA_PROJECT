package com.civicvote.voting.ledger;

import com.civicvote.voting.entity.Vote;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/** SHA-256 hashing for the per-election vote hash chain. */
@Component
public class VoteHasher {

    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    /** Deterministic starting hash of an election's chain. */
    public String genesisHash(Long electionId) {
        return sha256("CIVICVOTE-GENESIS|" + electionId);
    }

    /** Hash over the previous link + every field of the vote. */
    public String hash(Vote vote) {
        String payload = String.join("|",
                vote.getPreviousHash(),
                String.valueOf(vote.getElectionId()),
                String.valueOf(vote.getCandidateId()),
                String.valueOf(vote.getUserId()),
                vote.getCastAt().format(TS));
        return sha256(payload);
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
