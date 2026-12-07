package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.Rubrique;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RubriqueRepository extends JpaRepository<Rubrique, Long> {
    boolean existsByCode(String code);
    boolean existsByIdParent(Long idParent);
    List<Rubrique> findAllByOrderByCodeAsc();
}
