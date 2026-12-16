package sn.parkimarket.admin.application;

/** Une alerte vient d'être créée ; publié dans la transaction, traité après sa validation. */
public record AdminAlertOpened(String type) {}
