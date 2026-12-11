package com.xauusdpro99;

/** Display-only distance to a closed interval, in quote currency. */
final class ZonePositionMath {
    private ZonePositionMath() {}
    static double distance(double price, double lower, double upper) {
        if (!Double.isFinite(price) || price <= 0 || !Double.isFinite(lower) || !Double.isFinite(upper) || lower > upper) return Double.NaN;
        return Math.max(0, Math.max(lower-price, price-upper));
    }
    /** Independent minima; first candidate wins exact ties, as before. */
    static final class Nearest<T> {
        T supply, demand;
        double supplyDistance=Double.POSITIVE_INFINITY, demandDistance=Double.POSITIVE_INFINITY;
        void consider(T zone, boolean isSupply, double distance) {
            if(zone==null || !Double.isFinite(distance) || distance<0) return;
            if(isSupply && distance<supplyDistance){supply=zone;supplyDistance=distance;}
            if(!isSupply && distance<demandDistance){demand=zone;demandDistance=distance;}
        }
    }
}
