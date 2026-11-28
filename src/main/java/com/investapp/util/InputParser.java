package com.investapp.util;

import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Strict parsing of user-typed amounts and quantities. */
public final class InputParser {
    private static final Pattern AMOUNT = Pattern.compile("[0-9]+([.][0-9]{1,2})?");
    private static final Pattern QUANTITY = Pattern.compile("[0-9]+([.][0-9]{1,8})?");
    private static final BigDecimal MIN_QUANTITY = new BigDecimal("0.0001");

    private InputParser() {}

    /** Positive money amount with at most 2 decimals. */
    public static BigDecimal parseAmount(String text) {
        String s = text == null ? "" : text.trim();
        if (!AMOUNT.matcher(s).matches()) {
            throw amountError();
        }
        BigDecimal v = new BigDecimal(s);
        if (v.signum() <= 0) {
            throw amountError();
        }
        return v;
    }

    /** Asset quantity of at least 0.0001 with at most 8 decimals. */
    public static BigDecimal parseQuantity(String text) {
        String s = text == null ? "" : text.trim();
        if (!QUANTITY.matcher(s).matches()) {
            throw quantityError();
        }
        BigDecimal v = new BigDecimal(s);
        if (v.compareTo(MIN_QUANTITY) < 0) {
            throw quantityError();
        }
        return v;
    }

    private static ValidationException amountError() {
        return new ValidationException("Enter an amount like 250 or 250.50");
    }

    private static ValidationException quantityError() {
        return new ValidationException("Enter a quantity of at least 0.0001 (up to 8 decimals)");
    }
}
