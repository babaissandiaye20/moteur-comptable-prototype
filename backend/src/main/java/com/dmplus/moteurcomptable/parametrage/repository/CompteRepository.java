package com.dmplus.moteurcomptable.parametrage.repository;

import com.dmplus.moteurcomptable.parametrage.entity.Compte;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompteRepository extends JpaRepository<Compte, Long> {
    boolean existsByNumero(String numero);
    Optional<Compte> findByNumero(String numero);
    List<Compte> findAllByOrderByNumeroAsc();
}
