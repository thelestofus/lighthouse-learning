package com.lighthouse.learning.certification;

import java.security.SecureRandom;
import java.util.stream.Collectors;

final class CertificationIds {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int SUFFIX_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private CertificationIds() {
    }

    static String next() {
        return "CRT-" + RANDOM.ints(SUFFIX_LENGTH, 0, ALPHABET.length())
                .mapToObj(index -> String.valueOf(ALPHABET.charAt(index)))
                .collect(Collectors.joining());
    }
}
