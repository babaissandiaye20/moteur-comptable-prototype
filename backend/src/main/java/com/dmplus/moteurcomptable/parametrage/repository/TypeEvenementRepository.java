package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.TypeEvenement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TypeEvenementRepository extends JpaRepository<TypeEvenement, Long> {
    boolean existsByCode(String code);
    List<TypeEvenement> findAllByOrderByCodeAsc();
}
