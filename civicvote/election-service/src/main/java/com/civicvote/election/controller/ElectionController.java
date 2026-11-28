package com.civicvote.election.controller;

import com.civicvote.election.dto.*;
import com.civicvote.election.entity.ElectionStatus;
import com.civicvote.election.service.ElectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Election resource — RESTful URIs (nouns), HTTP verbs for actions, correct status codes.
 *
 *  GET    /elections                               200  authenticated  (?status=ACTIVE&search=&page=&size=&sort=)
 *  GET    /elections/{id}                          200  authenticated
 *  GET    /elections/{id}/status                   200  public (used by Voting/Result services)
 *  POST   /elections                               201  ADMIN  (+ Location header)
 *  PUT    /elections/{id}                          200  ADMIN  (full replace)
 *  PATCH  /elections/{id}                          200  ADMIN  (partial update)
 *  DELETE /elections/{id}                          204  ADMIN
 *  GET    /elections/{id}/candidates               200  public (used by Voting/Result services)
 *  GET    /elections/{id}/candidates/{cid}         200  authenticated
 *  POST   /elections/{id}/candidates               201  ADMIN
 *  PUT    /elections/{id}/candidates/{cid}         200  ADMIN
 *  DELETE /elections/{id}/candidates/{cid}         204  ADMIN
 *
 * Role checks use @PreAuthorize on the verified JWT role — client-supplied role headers are ignored.
 */
@RestController
@RequestMapping("/elections")
public class ElectionController {

    private final ElectionService electionService;

    public ElectionController(ElectionService electionService) {
        this.electionService = electionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> createElection(@Valid @RequestBody ElectionRequest request) {
        ElectionResponse created = electionService.createElection(request);
        return ResponseEntity.created(location("/{id}", created.getElectionId()))
                .body(ApiResponse.created("Election created", created));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ElectionResponse>>> getElections(
            @RequestParam(required = false) ElectionStatus status,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.ok("Elections retrieved",
                electionService.getElections(status, search, pageable)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ElectionResponse>> getElectionById(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Election retrieved", electionService.getElectionById(id)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> updateElection(@PathVariable @Positive Long id,
                                                                        @Valid @RequestBody ElectionRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Election updated", electionService.updateElection(id, request)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ElectionResponse>> patchElection(@PathVariable @Positive Long id,
                                                                       @Valid @RequestBody ElectionPatchRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Election updated", electionService.patchElection(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteElection(@PathVariable @Positive Long id) {
        electionService.deleteElection(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ElectionStatusResponse>> getElectionStatus(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Election status", electionService.getElectionStatus(id)));
    }

    // ---------------- Candidates (sub-resource) ----------------

    @PostMapping("/{id}/candidates")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CandidateResponse>> addCandidate(@PathVariable @Positive Long id,
                                                                       @Valid @RequestBody CandidateRequest request) {
        CandidateResponse created = electionService.addCandidate(id, request);
        return ResponseEntity.created(location("/{cid}", created.getCandidateId()))
                .body(ApiResponse.created("Candidate added", created));
    }

    @GetMapping("/{id}/candidates")
    public ResponseEntity<ApiResponse<List<CandidateResponse>>> getCandidates(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Candidates retrieved", electionService.getCandidates(id)));
    }

    @GetMapping("/{id}/candidates/{candidateId}")
    public ResponseEntity<ApiResponse<CandidateResponse>> getCandidate(@PathVariable @Positive Long id,
                                                                       @PathVariable @Positive Long candidateId) {
        return ResponseEntity.ok(ApiResponse.ok("Candidate retrieved", electionService.getCandidate(id, candidateId)));
    }

    @PutMapping("/{id}/candidates/{candidateId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<CandidateResponse>> updateCandidate(@PathVariable @Positive Long id,
                                                                          @PathVariable @Positive Long candidateId,
                                                                          @Valid @RequestBody CandidateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Candidate updated",
                electionService.updateCandidate(id, candidateId, request)));
    }

    @DeleteMapping("/{id}/candidates/{candidateId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteCandidate(@PathVariable @Positive Long id,
                                                @PathVariable @Positive Long candidateId) {
        electionService.deleteCandidate(id, candidateId);
        return ResponseEntity.noContent().build();
    }

    private URI location(String path, Object id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path(path).buildAndExpand(id).toUri();
    }
}
