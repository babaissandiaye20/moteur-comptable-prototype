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

    /** Nombre d'écritures produites avec cette version (requête SQL : le paramétrage ne dépend pas du module écriture). */
    @Query(value = "select count(*) from mc_ecriture_comptable where id_evenement_version = ?1", nativeQuery = true)
    long nombreEcritures(Long idVersion);

    /** Date comptable de la dernière écriture produite avec cette version. */
    @Query(value = "select max(date_comptable) from mc_ecriture_comptable where id_evenement_version = ?1", nativeQuery = true)
    java.time.LocalDate derniereDateComptable(Long idVersion);
}
