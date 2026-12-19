package com.distribumind.modules.auth.application.service;

import java.util.Locale;
import java.util.regex.Pattern;

final class OtpIdentity {
    static final String PHONE_DOMAIN = "@phone.phase-e.invalid";
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");
    private static final Pattern PHONE = Pattern.compile("\\+[1-9][0-9]{6,14}");

    private OtpIdentity() {}

    static String normalize(String input) {
        String value = input.strip().toLowerCase(Locale.ROOT);
        if (value.length() <= 180 && EMAIL.matcher(value).matches() && !value.endsWith(PHONE_DOMAIN)) return value;
        String phone = value.replaceAll("[ ().-]", "");
        if (PHONE.matcher(phone).matches()) return phone;
        throw new IllegalArgumentException("Enter an email address or an international phone number beginning with +.");
    }
}
