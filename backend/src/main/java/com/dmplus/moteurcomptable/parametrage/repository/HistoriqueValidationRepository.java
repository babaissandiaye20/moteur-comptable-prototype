package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.HistoriqueValidation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoriqueValidationRepository extends JpaRepository<HistoriqueValidation, Long> {
    List<HistoriqueValidation> findByIdEvenementVersionOrderByDateActionAscIdAsc(Long idEvenementVersion);
    void deleteByIdEvenementVersion(Long idEvenementVersion);
}
