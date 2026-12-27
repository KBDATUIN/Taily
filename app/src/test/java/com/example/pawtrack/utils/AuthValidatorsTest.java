package com.example.pawtrack.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AuthValidatorsTest {

    @Test
    public void emailValidationAcceptsNormalAddress() {
        assertTrue(AuthValidators.isValidEmail("person@example.com"));
        assertTrue(AuthValidators.isValidEmail("  pet.owner+otp@example.co.uk  "));
    }

    @Test
    public void emailValidationRejectsMissingParts() {
        assertFalse(AuthValidators.isValidEmail(null));
        assertFalse(AuthValidators.isValidEmail(""));
        assertFalse(AuthValidators.isValidEmail("missing-domain@"));
        assertFalse(AuthValidators.isValidEmail("@missing-local.com"));
        assertFalse(AuthValidators.isValidEmail("spaces are invalid@example.com"));
    }

    @Test
    public void passwordValidationRequiresEightCharacters() {
        assertFalse(AuthValidators.isValidPassword("1234567"));
        assertTrue(AuthValidators.isValidPassword("12345678"));
    }

    @Test
    public void otpValidationRequiresSixDigits() {
        assertFalse(AuthValidators.isSixDigitOtp("12345"));
        assertFalse(AuthValidators.isSixDigitOtp("1234567"));
        assertFalse(AuthValidators.isSixDigitOtp("12a456"));
        assertTrue(AuthValidators.isSixDigitOtp("123456"));
    }

    @Test
    public void passwordStrengthIncreasesForBetterPasswords() {
        assertEquals(0, AuthValidators.passwordStrength(""));
        assertEquals(1, AuthValidators.passwordStrength("password"));
        assertEquals(2, AuthValidators.passwordStrength("password1"));
        assertEquals(3, AuthValidators.passwordStrength("Password1"));
        assertEquals(4, AuthValidators.passwordStrength("Password1!Secure"));
    }

    @Test
    public void requirementChecksRespectPasswordShape() {
        assertFalse(AuthValidators.hasMixedCaseRequirement("password1"));
        assertTrue(AuthValidators.hasMixedCaseRequirement("Password1"));
        assertFalse(AuthValidators.hasNumberRequirement("Password"));
        assertTrue(AuthValidators.hasNumberRequirement("Password1"));
        assertFalse(AuthValidators.hasSymbolRequirement("Password1"));
        assertTrue(AuthValidators.hasSymbolRequirement("Password1!"));
    }
}
