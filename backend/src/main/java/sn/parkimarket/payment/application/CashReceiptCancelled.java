package sn.parkimarket.payment.application;

import java.util.UUID;
import sn.parkimarket.payment.domain.TransactionType;

/** 8.4 : l'administrateur juge qu'un encaissement direct n'a pas eu lieu ; les parts de la transaction sont à refaire. */
public record CashReceiptCancelled(TransactionType transactionType, UUID transactionId) {}
