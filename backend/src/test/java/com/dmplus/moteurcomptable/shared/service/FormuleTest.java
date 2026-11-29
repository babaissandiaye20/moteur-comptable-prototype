package com.dmplus.moteurcomptable.shared.service;

import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormuleTest {

    @Test
    void montant_seul_vaut_cent_pour_cent() {
        assertThat(Formule.coefficient("MONTANT")).isEqualByComparingTo("1");
        assertThat(Formule.coefficient(null)).isEqualByComparingTo("1");
        assertThat(Formule.coefficient(" montant ")).isEqualByComparingTo("1");
    }

    @Test
    void montant_fois_coefficient() {
        assertThat(Formule.coefficient("MONTANT * 0.5")).isEqualByComparingTo("0.5");
        assertThat(Formule.coefficient("MONTANT*0,25")).isEqualByComparingTo("0.25");
        assertThat(Formule.normaliser("montant * 1.0")).isEqualTo("MONTANT");
        assertThat(Formule.normaliser("MONTANT*0.50")).isEqualTo("MONTANT * 0.5");
    }

    @Test
    void autre_formule_refusee() {
        assertThatThrownBy(() -> Formule.coefficient("MONTANT + 10"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "FORMULE_INVALIDE");
        assertThatThrownBy(() -> Formule.coefficient("MONTANT * 0"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "FORMULE_INVALIDE");
    }
}
