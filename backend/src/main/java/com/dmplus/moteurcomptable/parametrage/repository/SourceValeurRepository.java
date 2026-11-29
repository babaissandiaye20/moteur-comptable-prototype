package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SourceValeurRepository extends JpaRepository<SourceValeur, Long> {
    boolean existsByIdEvenementAndCode(Long idEvenement, String code);
    List<SourceValeur> findAllByOrderByIdEvenementAscCodeAsc();
}
