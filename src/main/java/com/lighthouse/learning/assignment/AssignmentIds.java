package com.lighthouse.learning.assignment;

import java.security.SecureRandom;
import java.util.stream.Collectors;

final class AssignmentIds {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int SUFFIX_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AssignmentIds() {
    }

    static String next() {
        return "ASG-" + RANDOM.ints(SUFFIX_LENGTH, 0, ALPHABET.length())
                .mapToObj(index -> String.valueOf(ALPHABET.charAt(index)))
                .collect(Collectors.joining());
    }
}
