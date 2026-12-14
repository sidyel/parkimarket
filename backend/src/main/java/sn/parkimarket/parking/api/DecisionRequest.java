package sn.parkimarket.parking.api;

import jakarta.validation.constraints.NotNull;

/** @param version version de la fiche lue avant de décider */
public record DecisionRequest(@NotNull Long version) {}
