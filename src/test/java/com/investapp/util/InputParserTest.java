package com.investapp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class InputParserTest {
    @Test
    void parsesValidAmount() {
        assertEquals(new BigDecimal("1000.50"), InputParser.parseAmount(" 1000.50 "));
    }

    @Test
    void rejectsInvalidAmounts() {
        for (String bad : List.of("", "abc", "1,000", "-5", "0", "1.234")) {
            ValidationException e = assertThrows(ValidationException.class, () -> InputParser.parseAmount(bad));
            assertEquals("Enter an amount like 250 or 250.50", e.getMessage());
        }
        assertThrows(ValidationException.class, () -> InputParser.parseAmount(null));
    }

    @Test
    void parsesValidQuantity() {
        assertEquals(new BigDecimal("0.0001"), InputParser.parseQuantity("0.0001"));
    }

    @Test
    void rejectsInvalidQuantities() {
        for (String bad : List.of("", "x", "-1", "0", "0.00009", "1.123456789")) {
            ValidationException e = assertThrows(ValidationException.class, () -> InputParser.parseQuantity(bad));
            assertEquals("Enter a quantity of at least 0.0001 (up to 8 decimals)", e.getMessage());
        }
        assertThrows(ValidationException.class, () -> InputParser.parseQuantity(null));
    }
}
