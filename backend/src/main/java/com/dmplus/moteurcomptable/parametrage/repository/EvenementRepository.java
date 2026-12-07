package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EvenementRepository extends JpaRepository<Evenement, Long> {
    boolean existsByCode(String code);
    boolean existsByIdRubrique(Long idRubrique);
    List<Evenement> findByIdRubrique(Long idRubrique);
    Optional<Evenement> findByCode(String code);
    List<Evenement> findAllByOrderByCodeAsc();
}
