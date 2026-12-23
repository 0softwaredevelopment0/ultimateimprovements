package com.ultimateimprovements.mechanics.environment.radiation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadiationDecayFormulaTest {

    private static double eval(String source, double rad, double naturalDecay) {
        RadiationDecayFormula formula = RadiationDecayFormula.compile(source);
        assertTrue(formula.isValid(), () -> "formula should compile: " + formula.error());
        return formula.evaluate(rad, naturalDecay);
    }

    @Test
    @DisplayName("Default formula is proportional to current radiation and natural_decay")
    void defaultFormulaIsLinear() {
        assertEquals(0.0, eval(RadiationDecayFormula.DEFAULT_SOURCE, 0, 1), 0.0001);
        assertEquals(1.0, eval(RadiationDecayFormula.DEFAULT_SOURCE, 100, 1), 0.0001);
        assertEquals(5.0, eval(RadiationDecayFormula.DEFAULT_SOURCE, 500, 1), 0.0001);
        assertEquals(6.0, eval(RadiationDecayFormula.DEFAULT_SOURCE, 300, 2), 0.0001);
    }

    @Test
    @DisplayName("Formula can depend on current radiation with conditionals")
    void conditionalDecayBasedOnRadiationCount() {
        String source = "rad < 500 ? 0 : (rad < 2000 ? 2 : 10)";
        assertEquals(0.0, eval(source, 100, 1), 0.0001);
        assertEquals(2.0, eval(source, 1000, 1), 0.0001);
        assertEquals(10.0, eval(source, 5000, 1), 0.0001);
    }

    @Test
    @DisplayName("Formula supports arithmetic precedence, unary and power")
    void arithmeticOperators() {
        assertEquals(3.0, eval("(natural_decay + 1) * rad / 100", 100, 2), 0.0001);
        assertEquals(512.0, eval("2 ^ 3 ^ 2", 0, 1), 0.0001);
        assertEquals(-4.0, eval("-2 ^ 2", 0, 1), 0.0001);
        assertEquals(1.0, eval("7 % 3", 0, 1), 0.0001);
    }

    @Test
    @DisplayName("Formula supports math functions and boolean comparisons")
    void functionsAndComparisons() {
        assertEquals(10.0, eval("min(rad, 10)", 999, 1), 0.0001);
        assertEquals(20.0, eval("max(rad, 20)", 5, 1), 0.0001);
        assertEquals(5.0, eval("clamp(rad, 0, 5)", 99, 1), 0.0001);
        assertEquals(5.0, eval("sqrt(25)", 0, 1), 0.0001);
        assertEquals(3.0, eval("floor(3.9) + ceil(0.1) - round(1.4)", 0, 1), 0.0001);
        assertEquals(5.0, eval("rad >= 500 && rad < 1000 ? 5 : 1", 600, 1), 0.0001);
        assertEquals(4.0, eval("rad <= 0 || rad >= 7000 ? 4 : 1", 0, 1), 0.0001);
    }

    @Test
    @DisplayName("Ternary short-circuits so guarded division by zero is safe")
    void ternaryShortCircuits() {
        String source = "rad > 0 ? 100 / rad : 0";
        assertEquals(10.0, eval(source, 10, 1), 0.0001);
        assertEquals(0.0, eval(source, 0, 1), 0.0001);
    }

    @Test
    @DisplayName("Invalid formulas are rejected with an error")
    void invalidFormulasRejected() {
        assertFalse(RadiationDecayFormula.compile("unknown * rad").isValid());
        assertFalse(RadiationDecayFormula.compile("rad +").isValid());
        assertFalse(RadiationDecayFormula.compile("(rad + 1").isValid());
        assertFalse(RadiationDecayFormula.compile("nope(rad)").isValid());
        assertFalse(RadiationDecayFormula.compile("min(rad)").isValid());
        assertFalse(RadiationDecayFormula.compile("rad @ 2").isValid());
        assertFalse(RadiationDecayFormula.compile("").isValid());
    }

    @Test
    @DisplayName("Non-finite evaluation results return NaN so callers can fail closed")
    void nonFiniteResults() {
        RadiationDecayFormula divideByZero = RadiationDecayFormula.compile("1 / 0");
        assertTrue(divideByZero.isValid());
        assertTrue(Double.isNaN(divideByZero.evaluate(100, 1)));

        RadiationDecayFormula negativeSqrt = RadiationDecayFormula.compile("sqrt(rad - 1000)");
        assertTrue(negativeSqrt.isValid());
        assertTrue(Double.isNaN(negativeSqrt.evaluate(100, 1)));
    }
}
