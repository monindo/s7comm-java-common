package com.monindo.protocol.s7comm.support;

import com.monindo.protocol.s7comm.ConnectionClosedException;
import com.monindo.protocol.s7comm.Delivery;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.OverloadException;
import com.monindo.protocol.s7comm.S7CertificateException;
import com.monindo.protocol.s7comm.S7ErrorException;
import com.monindo.protocol.s7comm.S7Exception;
import com.monindo.protocol.s7comm.S7ItemException;
import com.monindo.protocol.s7comm.S7PasswordException;
import com.monindo.protocol.s7comm.S7PlusErrorException;
import com.monindo.protocol.s7comm.S7SymbolException;
import com.monindo.protocol.s7comm.S7TimeoutException;

/** One event can end several requests. Each one gets its own failure, because some were sent and others were not. */
public final class Failures {

    private Failures() {
    }

    /**
     * Gives a failure for a request.
     *
     * @param failure  what happened
     * @param delivery if this request can have reached the CPU
     * @return the same failure with this delivery
     */
    public static S7Exception with(S7Exception failure, Delivery delivery) {
        if (failure.delivery() == delivery) {
            return failure;
        }
        S7Exception own = switch (failure) {
            case S7TimeoutException e -> new S7TimeoutException(e.getMessage(), delivery);
            case ConnectionClosedException e -> new ConnectionClosedException(e.getMessage(), delivery);
            case MalformedMessageException e -> new MalformedMessageException(e.getMessage(), delivery);
            case OverloadException e -> new OverloadException(e.getMessage(), delivery);
            case S7ErrorException e -> e.withDelivery(delivery);
            case S7ItemException e -> e.withDelivery(delivery);
            case S7PlusErrorException e -> e.withDelivery(delivery);
            case S7SymbolException e -> e.withDelivery(delivery);
            case S7PasswordException e -> e.withDelivery(delivery);
            case S7CertificateException e -> e.withDelivery(delivery);
            default -> new S7Exception(failure.getMessage(), delivery);
        };
        own.initCause(failure);
        return own;
    }

    /**
     * Gives the failure of a request that was tried again.
     *
     * @param first  the failure of the first attempt
     * @param second the failure of the last attempt
     * @return the last failure, or the first one if only the first attempt was sent
     */
    public static S7Exception afterRetry(S7Exception first, S7Exception second) {
        return second.delivery() == Delivery.NOT_SENT ? first : second;
    }
}
