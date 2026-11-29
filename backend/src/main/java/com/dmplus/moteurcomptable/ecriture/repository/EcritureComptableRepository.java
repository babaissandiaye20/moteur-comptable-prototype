package com.dmplus.moteurcomptable.ecriture.repository;

import com.dmplus.moteurcomptable.ecriture.entity.EcritureComptable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EcritureComptableRepository extends JpaRepository<EcritureComptable, Long> {
    List<EcritureComptable> findAllByOrderByIdDesc();
}
