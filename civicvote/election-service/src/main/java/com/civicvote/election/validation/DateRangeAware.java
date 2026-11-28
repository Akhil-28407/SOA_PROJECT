package com.civicvote.election.validation;

import java.time.LocalDateTime;

/** Implemented by request DTOs that carry an election date range. */
public interface DateRangeAware {
    LocalDateTime getStartDate();
    LocalDateTime getEndDate();
}
