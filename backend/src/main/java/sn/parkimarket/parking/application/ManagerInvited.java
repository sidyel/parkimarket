package sn.parkimarket.parking.application;

/** Invitation d'un numéro sans compte : le SMS part une fois la transaction validée. */
record ManagerInvited(String phone, String establishments) {}
