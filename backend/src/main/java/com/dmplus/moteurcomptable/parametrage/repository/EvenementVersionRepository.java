package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.StatutVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface EvenementVersionRepository extends JpaRepository<EvenementVersion, Long> {
    List<EvenementVersion> findByIdEvenementAndStatut(Long idEvenement, StatutVersion statut);
    List<EvenementVersion> findAllByOrderByIdEvenementAscNumeroVersionDesc();

    @Query("select coalesce(max(v.numeroVersion), 0) from EvenementVersion v where v.idEvenement = ?1")
    int dernierNumero(Long idEvenement);
}
