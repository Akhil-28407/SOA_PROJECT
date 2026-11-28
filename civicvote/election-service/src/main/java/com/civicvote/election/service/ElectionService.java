package com.civicvote.election.service;

import com.civicvote.election.dto.*;
import com.civicvote.election.entity.Candidate;
import com.civicvote.election.entity.Election;
import com.civicvote.election.entity.ElectionStatus;
import com.civicvote.election.exception.BusinessRuleException;
import com.civicvote.election.exception.CandidateNotFoundException;
import com.civicvote.election.exception.ConflictException;
import com.civicvote.election.exception.ElectionNotFoundException;
import com.civicvote.election.repository.CandidateRepository;
import com.civicvote.election.repository.ElectionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Election & candidate management.
 *
 * Transactions: the class default is {@code @Transactional(readOnly = true)} (no dirty checking,
 * read-only DB hint); every write method overrides it with {@code @Transactional}, so a method either
 * commits completely or rolls back completely on any RuntimeException.
 *
 * Tamper-resistance rules:
 *  - CLOSED elections are immutable (no edits, no candidate changes).
 *  - An ACTIVE election cannot be deleted, and its candidates cannot be removed/renamed
 *    (votes may already reference them).
 */
@Service
@Transactional(readOnly = true)
public class ElectionService {

    private final ElectionRepository electionRepository;
    private final CandidateRepository candidateRepository;

    public ElectionService(ElectionRepository electionRepository,
                           CandidateRepository candidateRepository) {
        this.electionRepository = electionRepository;
        this.candidateRepository = candidateRepository;
    }

    // ===================== Elections =====================

    @Transactional
    public ElectionResponse createElection(ElectionRequest request) {
        if (!request.getEndDate().isAfter(LocalDateTime.now())) {
            throw new BusinessRuleException("endDate must be in the future");
        }
        if (electionRepository.existsByTitleIgnoreCase(request.getTitle().trim())) {
            throw new ConflictException("An election titled '" + request.getTitle().trim() + "' already exists");
        }

        Election election = new Election();
        applyFull(election, request);
        return mapToResponse(electionRepository.save(election));
    }

    public PageResponse<ElectionResponse> getElections(ElectionStatus status, String search, Pageable pageable) {
        LocalDateTime now = LocalDateTime.now();
        Page<Election> page;
        if (search != null && !search.isBlank()) {
            page = electionRepository.findByTitleContainingIgnoreCase(search.trim(), pageable);
        } else if (status == ElectionStatus.ACTIVE) {
            page = electionRepository.findActive(now, pageable);
        } else if (status == ElectionStatus.UPCOMING) {
            page = electionRepository.findUpcoming(now, pageable);
        } else if (status == ElectionStatus.CLOSED) {
            page = electionRepository.findClosed(now, pageable);
        } else {
            page = electionRepository.findAll(pageable);
        }
        return PageResponse.from(page.map(this::mapToResponse));
    }

    /** Kept for backward compatibility with existing callers. */
    public List<ElectionResponse> getAllElections() {
        return electionRepository.findAll().stream().map(this::mapToResponse).toList();
    }

    public ElectionResponse getElectionById(Long id) {
        return mapToResponse(electionRepository.findWithCandidatesById(id)
                .orElseThrow(() -> notFound(id)));
    }

    /** PUT — replaces all editable fields. */
    @Transactional
    public ElectionResponse updateElection(Long id, ElectionRequest request) {
        Election election = findElection(id);
        ensureNotClosed(election, "update");
        ensureStartNotMovedWhileActive(election, request.getStartDate());
        if (electionRepository.existsByTitleIgnoreCaseAndIdNot(request.getTitle().trim(), id)) {
            throw new ConflictException("An election titled '" + request.getTitle().trim() + "' already exists");
        }
        applyFull(election, request);
        // saveAndFlush forces the UPDATE now, so the @Version check happens here (409 on a concurrent
        // edit) and the response carries the incremented version.
        return mapToResponse(electionRepository.saveAndFlush(election));
    }

    /** PATCH — applies only the supplied fields. */
    @Transactional
    public ElectionResponse patchElection(Long id, ElectionPatchRequest request) {
        Election election = findElection(id);
        ensureNotClosed(election, "update");
        if (request.getStartDate() != null) {
            ensureStartNotMovedWhileActive(election, request.getStartDate());
        }

        if (request.getTitle() != null) {
            if (electionRepository.existsByTitleIgnoreCaseAndIdNot(request.getTitle().trim(), id)) {
                throw new ConflictException("An election titled '" + request.getTitle().trim() + "' already exists");
            }
            election.setTitle(request.getTitle().trim());
        }
        if (request.getDescription() != null) {
            election.setDescription(request.getDescription());
        }
        LocalDateTime newStart = request.getStartDate() != null ? request.getStartDate() : election.getStartDate();
        LocalDateTime newEnd = request.getEndDate() != null ? request.getEndDate() : election.getEndDate();
        if (!newEnd.isAfter(newStart)) {
            throw new BusinessRuleException("endDate must be after startDate");
        }
        election.setStartDate(newStart);
        election.setEndDate(newEnd);
        return mapToResponse(electionRepository.saveAndFlush(election));
    }

    @Transactional
    public void deleteElection(Long id) {
        Election election = findElection(id);
        if (election.getStatus() == ElectionStatus.ACTIVE) {
            throw new ConflictException("Cannot delete an election while voting is in progress (status ACTIVE)");
        }
        electionRepository.delete(election); // cascades to candidates (CascadeType.ALL + orphanRemoval)
    }

    public ElectionStatusResponse getElectionStatus(Long electionId) {
        Election election = findElection(electionId);
        return new ElectionStatusResponse(election.getId(), election.getTitle(), election.getStatus(),
                election.getStartDate(), election.getEndDate());
    }

    // ===================== Candidates =====================

    @Transactional
    public CandidateResponse addCandidate(Long electionId, CandidateRequest request) {
        Election election = findElection(electionId);
        ensureNotClosed(election, "add candidates to");
        String name = request.getCandidateName().trim();
        if (candidateRepository.existsByElectionIdAndNameIgnoreCase(electionId, name)) {
            throw new ConflictException("Candidate '" + name + "' already exists in election " + electionId);
        }

        Candidate candidate = new Candidate(name, request.getDescription(), election);
        election.addCandidate(candidate);
        return mapCandidateToResponse(candidateRepository.save(candidate));
    }

    public List<CandidateResponse> getCandidates(Long electionId) {
        if (!electionRepository.existsById(electionId)) {
            throw notFound(electionId);
        }
        return candidateRepository.findByElectionIdOrderByIdAsc(electionId).stream()
                .map(this::mapCandidateToResponse)
                .toList();
    }

    public CandidateResponse getCandidate(Long electionId, Long candidateId) {
        return mapCandidateToResponse(findCandidate(electionId, candidateId));
    }

    @Transactional
    public CandidateResponse updateCandidate(Long electionId, Long candidateId, CandidateRequest request) {
        Candidate candidate = findCandidate(electionId, candidateId);
        Election election = candidate.getElection();
        ensureNotClosed(election, "modify candidates of");
        if (election.getStatus() == ElectionStatus.ACTIVE) {
            throw new ConflictException("Candidates cannot be changed while voting is in progress");
        }
        String name = request.getCandidateName().trim();
        if (candidateRepository.existsByElectionIdAndNameIgnoreCaseAndIdNot(electionId, name, candidateId)) {
            throw new ConflictException("Candidate '" + name + "' already exists in election " + electionId);
        }
        candidate.setName(name);
        candidate.setDescription(request.getDescription());
        return mapCandidateToResponse(candidate);
    }

    @Transactional
    public void deleteCandidate(Long electionId, Long candidateId) {
        Candidate candidate = findCandidate(electionId, candidateId);
        Election election = candidate.getElection();
        if (election.getStatus() != ElectionStatus.UPCOMING) {
            throw new ConflictException("Candidates can only be removed before voting starts (status "
                    + election.getStatus() + ")");
        }
        election.removeCandidate(candidate); // orphanRemoval deletes the row
    }

    // ===================== Helpers =====================

    private Election findElection(Long id) {
        return electionRepository.findById(id).orElseThrow(() -> notFound(id));
    }

    private Candidate findCandidate(Long electionId, Long candidateId) {
        if (!electionRepository.existsById(electionId)) {
            throw notFound(electionId);
        }
        return candidateRepository.findByIdAndElectionId(candidateId, electionId)
                .orElseThrow(() -> new CandidateNotFoundException(
                        "Candidate " + candidateId + " not found in election " + electionId));
    }

    private ElectionNotFoundException notFound(Long id) {
        return new ElectionNotFoundException("Election not found with id: " + id);
    }

    private void ensureNotClosed(Election election, String action) {
        if (election.getStatus() == ElectionStatus.CLOSED) {
            throw new ConflictException("Cannot " + action + " a CLOSED election — closed elections are immutable");
        }
    }

    private void ensureStartNotMovedWhileActive(Election election, LocalDateTime newStart) {
        if (election.getStatus() == ElectionStatus.ACTIVE && !newStart.equals(election.getStartDate())) {
            throw new ConflictException("startDate cannot be changed once voting has started");
        }
    }

    private void applyFull(Election election, ElectionRequest request) {
        election.setTitle(request.getTitle().trim());
        election.setDescription(request.getDescription());
        election.setStartDate(request.getStartDate());
        election.setEndDate(request.getEndDate());
    }

    private ElectionResponse mapToResponse(Election election) {
        ElectionResponse response = new ElectionResponse();
        response.setElectionId(election.getElectionId());
        response.setTitle(election.getTitle());
        response.setDescription(election.getDescription());
        response.setStartDate(election.getStartDate());
        response.setEndDate(election.getEndDate());
        response.setStatus(election.getStatus());
        response.setCreatedAt(election.getCreatedAt());
        response.setUpdatedAt(election.getUpdatedAt());
        response.setVersion(election.getVersion());

        List<CandidateResponse> candidates = election.getCandidates() == null ? List.of()
                : election.getCandidates().stream().map(this::mapCandidateToResponse).toList();
        response.setCandidates(candidates);
        response.setCandidateCount(candidates.size());
        return response;
    }

    private CandidateResponse mapCandidateToResponse(Candidate candidate) {
        CandidateResponse response = new CandidateResponse();
        response.setCandidateId(candidate.getCandidateId());
        response.setElectionId(candidate.getElection() != null ? candidate.getElection().getElectionId() : null);
        response.setCandidateName(candidate.getCandidateName());
        response.setDescription(candidate.getDescription());
        response.setCreatedAt(candidate.getCreatedAt());
        return response;
    }
}
