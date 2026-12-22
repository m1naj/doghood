package com.doghood.places.repo;

import com.doghood.places.domain.PlaceSuggestion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaceSuggestionRepository extends JpaRepository<PlaceSuggestion, UUID> {

    List<PlaceSuggestion> findAllBySuggestedByOrderByCreatedAtDescIdDesc(UUID suggestedBy);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select suggestion from PlaceSuggestion suggestion where suggestion.id = :id")
    Optional<PlaceSuggestion> findForUpdate(@Param("id") UUID id);
}
