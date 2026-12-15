package sn.parkimarket.finance.domain;

import sn.parkimarket.common.money.Money;

/**
 * Commission de la plateforme et répartition d'un paiement (section 8). Pur : le taux (en points de base)
 * et le plafond viennent de `commission_rates`, jamais d'ici. La caution et les frais de service n'entrent
 * pas dans la base (8.2).
 */
public final class CommissionCalculator {

    private CommissionCalculator() {}

    /**
     * @param cap plafond de la commission (vente), ou null
     * @return la commission, arrondie à l'unité inférieure (RG-01)
     */
    public static long commission(long base, int rateBp, Long cap) {
        long commission = Money.share(base, rateBp);
        return cap == null ? commission : Math.min(commission, cap);
    }

    /** Acompte sécurisé : une part du total, arrondie à l'unité inférieure. */
    public static long depositAmount(long total, int depositBp) {
        return Money.share(total, depositBp);
    }

    /**
     * Paiement sécurisé (8.1) : le client paie la base et les frais de service à la plateforme, qui garde
     * la commission et les frais, et reverse le reste.
     *
     * @param clientPays base + frais de service
     * @param ownerPayout part reversée à l'établissement à la libération des fonds
     */
    public record Online(long clientPays, long commission, long serviceFee, long ownerPayout) {}

    public static Online online(long commissionBase, long serviceFee, int rateBp, Long cap) {
        long commission = commission(commissionBase, rateBp, cap);
        return new Online(commissionBase + serviceFee, commission, serviceFee, commissionBase - commission);
    }

    /**
     * Mode mixte, acompte en ligne et solde direct (8.1). La commission, calculée sur le total, est retenue
     * d'abord sur l'acompte ; si l'acompte est plus petit, tout l'acompte est retenu et l'établissement doit
     * le reste.
     *
     * @param retainedOnDeposit part de l'acompte gardée par la plateforme
     * @param ownerPayout reste de l'acompte, reversé à l'établissement
     * @param dueByOwner commission que l'établissement doit encore à la plateforme
     * @param cashToOwner solde payé directement à l'établissement
     */
    public record Mixed(
            long deposit,
            long commission,
            long retainedOnDeposit,
            long ownerPayout,
            long dueByOwner,
            long cashToOwner) {}

    public static Mixed mixed(long total, long deposit, int rateBp, Long cap) {
        if (deposit < 0 || deposit > total) {
            throw new IllegalArgumentException("Acompte hors du total : " + deposit);
        }
        long commission = commission(total, rateBp, cap);
        long retained = Math.min(deposit, commission);
        return new Mixed(deposit, commission, retained, deposit - retained, commission - retained, total - deposit);
    }
}
