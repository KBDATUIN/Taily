package com.example.pawtrack.utils;

import java.util.regex.Pattern;

/** Pure validation helpers shared by the authentication screens. */
public final class AuthValidators {

    public static final int PASSWORD_MIN_LENGTH = 8;
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);

    private AuthValidators() {
    }

    public static boolean isValidEmail(String email) {
        return email != null
                && !email.trim().isEmpty()
                && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static boolean isValidName(String name) {
        return name != null && name.trim().length() >= 2;
    }

    public static boolean isValidPassword(String password) {
        return password != null && password.length() >= PASSWORD_MIN_LENGTH;
    }

    public static boolean passwordsMatch(String password, String confirmation) {
        return password != null && password.equals(confirmation);
    }

    public static boolean isSixDigitOtp(String otp) {
        return otp != null && otp.matches("\\d{6}");
    }

    public static int passwordStrength(String password) {
        if (password == null || password.isEmpty()) {
            return 0;
        }
        int score = 0;
        if (password.length() >= PASSWORD_MIN_LENGTH) {
            score++;
        }
        if (password.length() >= 12) {
            score++;
        }
        if (password.matches(".*[A-Za-z].*") && password.matches(".*\\d.*")) {
            score++;
        }
        if (password.matches(".*[a-z].*") && password.matches(".*[A-Z].*")) {
            score++;
        }
        if (password.matches(".*[^A-Za-z0-9].*")) {
            score++;
        }
        return Math.min(score, 4);
    }

    public static boolean hasLengthRequirement(String password) {
        return isValidPassword(password);
    }

    public static boolean hasMixedCaseRequirement(String password) {
        return password != null
                && password.matches(".*[a-z].*")
                && password.matches(".*[A-Z].*");
    }

    public static boolean hasNumberRequirement(String password) {
        return password != null && password.matches(".*\\d.*");
    }

    public static boolean hasSymbolRequirement(String password) {
        return password != null && password.matches(".*[^A-Za-z0-9].*");
    }
}
