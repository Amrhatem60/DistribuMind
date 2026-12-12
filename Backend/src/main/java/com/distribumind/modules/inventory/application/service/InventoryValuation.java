package com.distribumind.modules.inventory.application.service;

import com.distribumind.shared.exception.ConflictException;
import java.math.BigDecimal;
import java.math.RoundingMode;

final class InventoryValuation {
    static final BigDecimal ZERO = new BigDecimal("0.000000");
    static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999999999.999");
    static final BigDecimal MAX_UNIT_COST = new BigDecimal("999999999999.999999");
    private static final BigDecimal MAX_VALUE = new BigDecimal("9999999999999999999999999999.999999");

    enum State { EMPTY, KNOWN, INCOMPLETE, PENDING_OPENING }

    record Effect(BigDecimal quantity, BigDecimal knownValue, State state,
                  BigDecimal carryingDelta, BigDecimal unitCost) {}

    private InventoryValuation() {}

    static Effect apply(BigDecimal quantity, BigDecimal knownValue, State state,
                        BigDecimal delta, BigDecimal incomingValue) {
        if (state == State.PENDING_OPENING && quantity.signum() > 0) {
            throw new ConflictException("Inventory valuation is held pending an approved opening balance");
        }
        if (quantity.signum() == 0) {
            knownValue = ZERO;
            state = State.EMPTY;
        }
        BigDecimal remaining = quantity.add(delta);
        if (remaining.signum() < 0 || remaining.compareTo(MAX_QUANTITY) > 0) {
            throw new ConflictException("Inventory quantity would be outside the supported range");
        }
        if (delta.signum() > 0) {
            if (incomingValue == null) {
                return new Effect(remaining, knownValue, State.INCOMPLETE, null, null);
            }
            BigDecimal value = checkedValue(incomingValue);
            BigDecimal subtotal = checkedValue(knownValue.add(value));
            return new Effect(remaining, subtotal, state == State.INCOMPLETE ? state : State.KNOWN,
                    value, unitCost(value, delta));
        }
        if (state != State.KNOWN) {
            throw new ConflictException("Inventory issue requires complete approved carrying value");
        }
        BigDecimal issued = remaining.signum() == 0 ? knownValue
                : knownValue.multiply(delta.negate()).divide(quantity, 6, RoundingMode.HALF_UP);
        return new Effect(remaining, knownValue.subtract(issued),
                remaining.signum() == 0 ? State.EMPTY : State.KNOWN,
                issued.negate(), unitCost(issued, delta.negate()));
    }

    static BigDecimal cumulativeReceiptValue(BigDecimal value, BigDecimal reversed, BigDecimal original) {
        return reversed.compareTo(original) == 0 ? value
                : value.multiply(reversed).divide(original, 6, RoundingMode.HALF_UP);
    }

    static BigDecimal checkedValue(BigDecimal value) {
        if (value.signum() < 0 || value.compareTo(MAX_VALUE) > 0) {
            throw new ConflictException("Inventory carrying value would be outside the supported range");
        }
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    static BigDecimal unitCost(BigDecimal absoluteValue, BigDecimal quantity) {
        BigDecimal cost = absoluteValue.divide(quantity, 6, RoundingMode.HALF_UP);
        if (cost.compareTo(new BigDecimal("9999999999999999.999999")) > 0) {
            throw new ConflictException("Inventory unit cost would be outside the supported range");
        }
        return cost;
    }
}
