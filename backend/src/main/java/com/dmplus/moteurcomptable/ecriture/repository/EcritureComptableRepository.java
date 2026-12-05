package com.dmplus.moteurcomptable.ecriture.repository;

import com.dmplus.moteurcomptable.ecriture.entity.EcritureComptable;
import com.dmplus.moteurcomptable.ecriture.entity.StatutEcriture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EcritureComptableRepository extends JpaRepository<EcritureComptable, Long> {
    List<EcritureComptable> findAllByOrderByIdDesc();

    /** Les écritures non annulées déjà produites pour une opération de l'application source. */
    List<EcritureComptable> findByApplicationSourceAndReferenceOperationSourceAndStatutNot(
            String applicationSource, String referenceOperationSource, StatutEcriture statut);

    /**
     * Verrou PostgreSQL tenu jusqu'à la fin de la transaction, sur une opération de l'application source :
     * deux demandes simultanées pour la même opération passent l'une après l'autre, la seconde voit le doublon.
     */
    @Query(value = "select pg_advisory_xact_lock(hashtextextended(:cle, 0))", nativeQuery = true)
    Object verrouillerOperation(@Param("cle") String cle);
}
