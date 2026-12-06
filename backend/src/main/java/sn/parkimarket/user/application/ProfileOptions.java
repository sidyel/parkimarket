package sn.parkimarket.user.application;

import java.util.List;

public record ProfileOptions(List<String> locales, int photoMaxBytes) {}
