package com.dmplus.moteurcomptable.ecriture.repository;

import com.dmplus.moteurcomptable.ecriture.entity.EcritureComptable;
import com.dmplus.moteurcomptable.ecriture.entity.StatutEcriture;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EcritureComptableRepository extends JpaRepository<EcritureComptable, Long> {
    List<EcritureComptable> findAllByOrderByIdDesc();

    /** Les écritures non annulées déjà produites pour une opération de l'application source. */
    List<EcritureComptable> findByApplicationSourceAndReferenceOperationSourceAndStatutNot(
            String applicationSource, String referenceOperationSource, StatutEcriture statut);
}
