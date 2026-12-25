package com.monindo.protocol.s7comm.plus;

import java.math.BigInteger;

/** The curve y^2 = x^3 - x + b of the public keys of the CPUs, with the coordinate x only. */
final class KeyCurve {

    /** The number of its points. */
    static final BigInteger ORDER = new BigInteger("100000000000000000000f368cda5cdb2ebfc69c7", 16);
    /** The coordinate x of its generator. */
    static final BigInteger GENERATOR = new BigInteger("7d2ed8e2846e58d74a7a613285471707a39d0c8e", 16);
    private static final BigInteger P = new BigInteger("ffffffffffffffffffffffffffffffffffffffd1", 16);
    private static final BigInteger B = new BigInteger("fdec56a0f1a148a7ca6f04463a24f5f56c3f3a4f", 16);
    private static final BigInteger B4 = B.shiftLeft(2);
    private static final BigInteger B8 = B.shiftLeft(3);

    /** A point as x / z; z is 0 for the point at infinity. */
    private record Point(BigInteger x, BigInteger z) {
    }

    private KeyCurve() {
    }

    private static BigInteger times(BigInteger a, BigInteger b) {
        return a.multiply(b).mod(P);
    }

    private static Point twice(Point p) {
        BigInteger xx = times(p.x, p.x);
        BigInteger zz = times(p.z, p.z);
        BigInteger xz = times(p.x, p.z);
        BigInteger square = xx.add(zz);
        BigInteger x = times(square, square).subtract(times(B8, times(xz, zz))).mod(P);
        BigInteger z = times(xz.shiftLeft(2), xx.subtract(zz)).add(times(B4, times(zz, zz))).mod(P);
        return new Point(x, z);
    }

    /** The sum of two points whose difference has the coordinate {@code difference}. */
    private static Point sum(Point p, Point q, BigInteger difference) {
        BigInteger a = times(p.x, q.z);
        BigInteger b = times(q.x, p.z);
        BigInteger zz = times(p.z, q.z);
        BigInteger cross = times(a.subtract(b), a.subtract(b));
        BigInteger x = times(a.add(b).shiftLeft(1), times(p.x, q.x).subtract(zz)).add(times(B4, times(zz, zz)))
                .subtract(times(difference, cross)).mod(P);
        return new Point(x, cross);
    }

    /**
     * Multiplies a point.
     *
     * @param scalar the factor, not negative
     * @param x      the coordinate of the point
     * @return the coordinate of the result, or 0 for the point at infinity
     */
    static BigInteger multiply(BigInteger scalar, BigInteger x) {
        BigInteger base = x.mod(P);
        Point low = new Point(BigInteger.ONE, BigInteger.ZERO);
        Point high = new Point(base, BigInteger.ONE);
        for (int bit = scalar.bitLength() - 1; bit >= 0; bit--) {
            Point total = sum(low, high, base);
            if (scalar.testBit(bit)) {
                low = total;
                high = twice(high);
            } else {
                high = total;
                low = twice(low);
            }
        }
        return low.z.signum() == 0 ? BigInteger.ZERO : times(low.x, low.z.modInverse(P));
    }
}
