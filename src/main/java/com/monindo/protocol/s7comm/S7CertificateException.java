package com.monindo.protocol.s7comm;

import java.io.Serial;
import java.security.cert.X509Certificate;
import java.util.Objects;
import java.util.Optional;

/**
 * The client does not trust the certificate of the CPU. It ended the connection before it sent a password or a request for
 * a value.
 *
 * <p>Show {@link #sha256()} to a person who can compare it with the project of the CPU. {@link Reason#ANOTHER_THAN_TRUSTED}
 * is more serious than {@link Reason#NOT_TRUSTED_YET}: somebody replaced the CPU or its certificate, or an attacker answers.
 */
public final class S7CertificateException extends S7Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    /** Why the certificate is refused. */
    public enum Reason {
        /** The application did not name a certificate yet. */
        NOT_TRUSTED_YET,
        /** The application trusts one certificate, and the CPU has another one. */
        ANOTHER_THAN_TRUSTED,
        /** No authority of the trust store signed the certificate, or it is not valid now. */
        NOT_SIGNED_BY_AUTHORITY,
        /** The certificate is good, but it does not name the host. */
        WRONG_HOST
    }

    /** Why the certificate is refused. */
    private final Reason reason;
    /** The certificate of the CPU. */
    private final X509Certificate certificate;
    /** Its hash. */
    private final String sha256;
    /** The hash that the application trusts, or null. */
    private final String expected;

    /**
     * Creates the failure.
     *
     * @param reason      why the certificate is refused
     * @param message     a description for developers, without peer data
     * @param certificate the certificate that the CPU showed
     * @param sha256      its SHA-256, in hexadecimal
     * @param expected    the SHA-256 that the application trusts, or {@code null}
     * @param delivery    if the request can have reached the CPU
     */
    public S7CertificateException(Reason reason, String message, X509Certificate certificate, String sha256,
            String expected, Delivery delivery) {
        super(message, delivery, FailureClass.CONNECTION, InstallerHint.CERTIFICATE_NOT_TRUSTED);
        this.reason = Objects.requireNonNull(reason, "reason");
        this.certificate = Objects.requireNonNull(certificate, "certificate");
        this.sha256 = Objects.requireNonNull(sha256, "sha256");
        this.expected = expected;
    }

    /**
     * Gives the same failure for a request that needed this one first.
     *
     * @param newDelivery if that request can have reached the CPU
     * @return the failure
     */
    public S7CertificateException withDelivery(Delivery newDelivery) {
        return new S7CertificateException(reason, getMessage(), certificate, sha256, expected, newDelivery);
    }

    /**
     * Returns why the certificate is refused.
     *
     * @return the reason
     */
    public Reason reason() {
        return reason;
    }

    /**
     * Returns the certificate that the CPU showed. Nobody checked its names: do not take them for the truth.
     *
     * @return the certificate
     */
    public X509Certificate certificate() {
        return certificate;
    }

    /**
     * Returns the SHA-256 of the certificate.
     *
     * @return 64 hexadecimal digits
     */
    public String sha256() {
        return sha256;
    }

    /**
     * Returns the SHA-256 that the application trusts.
     *
     * @return 64 hexadecimal digits, or empty if the application did not name a certificate
     */
    public Optional<String> expectedSha256() {
        return Optional.ofNullable(expected);
    }
}
