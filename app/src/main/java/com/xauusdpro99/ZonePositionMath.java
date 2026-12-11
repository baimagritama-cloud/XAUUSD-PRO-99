package com.xauusdpro99;

/** Display-only distance to a closed interval, in quote currency. */
final class ZonePositionMath {
    private ZonePositionMath() {}
    static double distance(double price, double lower, double upper) {
        if (!Double.isFinite(price) || price <= 0 || !Double.isFinite(lower) || !Double.isFinite(upper) || lower > upper) return Double.NaN;
        return Math.max(0, Math.max(lower-price, price-upper));
    }
}
