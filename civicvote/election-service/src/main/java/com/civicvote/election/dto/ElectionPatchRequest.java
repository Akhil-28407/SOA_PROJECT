package com.civicvote.election.dto;

import com.civicvote.election.validation.DateRangeAware;
import com.civicvote.election.validation.ValidDateRange;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

/**
 * Partial update used by PATCH /elections/{id}: only non-null fields are applied.
 * (PUT replaces the whole resource; PATCH modifies part of it.)
 */
@ValidDateRange
public class ElectionPatchRequest implements DateRangeAware {

    @Size(min = 3, max = 200, message = "Title must be between 3 and 200 characters")
    @Pattern(regexp = ".*\\S.*", message = "Title must not be blank")
    private String title;

    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    private String description;

    private LocalDateTime startDate;
    private LocalDateTime endDate;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    @Override
    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    @Override
    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }
}
