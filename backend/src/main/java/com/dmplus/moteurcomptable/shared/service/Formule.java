package com.dmplus.moteurcomptable.shared.service;

import com.dmplus.moteurcomptable.shared.exception.MoteurException;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les formules d'un mouvement, comme dans la maquette du lead :
 * « MONTANT » (100 % de la source) ou « MONTANT * coefficient » (ex. MONTANT * 0.5 pour 50 %).
 */
public final class Formule {

    private static final Pattern AVEC_COEFFICIENT = Pattern.compile("^MONTANT\\s*\\*\\s*(\\d+(?:[.,]\\d+)?)$");

    private Formule() {
    }

    /** Le coefficient appliqué au montant de la source. Refuse toute autre écriture de formule. */
    public static BigDecimal coefficient(String formule) {
        String f = formule == null || formule.isBlank() ? "MONTANT" : formule.trim().toUpperCase();
        if (f.equals("MONTANT")) {
            return BigDecimal.ONE;
        }
        Matcher m = AVEC_COEFFICIENT.matcher(f);
        if (!m.matches()) {
            throw new MoteurException("FORMULE_INVALIDE",
                    "Formule « " + formule + " » non prise en charge : utilisez MONTANT ou MONTANT * coefficient (ex. MONTANT * 0.5)");
        }
        BigDecimal k = new BigDecimal(m.group(1).replace(',', '.'));
        if (k.signum() <= 0) {
            throw new MoteurException("FORMULE_INVALIDE", "Le coefficient de la formule doit être supérieur à zéro");
        }
        return k;
    }

    /** Forme rangée de la formule, enregistrée en base. */
    public static String normaliser(String formule) {
        BigDecimal k = coefficient(formule);
        return k.compareTo(BigDecimal.ONE) == 0 ? "MONTANT" : "MONTANT * " + k.stripTrailingZeros().toPlainString();
    }
}
