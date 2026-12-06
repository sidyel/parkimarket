package sn.parkimarket.user.application;

import java.time.LocalDate;

/** Champs que le titulaire peut modifier ; les champs facultatifs absents sont effacés. */
public record ProfileUpdate(
        String firstName, String lastName, String address, String city, LocalDate birthDate, String locale) {}
