package com.monindo.protocol.s7comm.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.ConnectionClosedException;
import com.monindo.protocol.s7comm.ConnectionRefusedException;
import com.monindo.protocol.s7comm.Delivery;
import com.monindo.protocol.s7comm.FailureClass;
import com.monindo.protocol.s7comm.InstallerHint;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.OverloadException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7CertificateException;
import com.monindo.protocol.s7comm.S7ErrorException;
import com.monindo.protocol.s7comm.S7Exception;
import com.monindo.protocol.s7comm.S7ItemException;
import com.monindo.protocol.s7comm.S7PasswordException;
import com.monindo.protocol.s7comm.S7PlusErrorException;
import com.monindo.protocol.s7comm.S7SymbolException;
import com.monindo.protocol.s7comm.S7TimeoutException;
import java.security.KeyStore;
import java.util.List;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import org.junit.jupiter.api.Test;

class FailuresTest {

    private static void is(S7Exception e, Delivery delivery, FailureClass about, InstallerHint... hints) {
        assertThat(e.delivery()).as(e.getMessage()).isEqualTo(delivery);
        assertThat(e.failureClass()).as(e.getMessage()).isEqualTo(about);
        assertThat(e.hints()).as(e.getMessage()).containsExactly(hints);
    }

    @Test
    void eachFailureTellsWhatItIsAbout() {
        is(new S7TimeoutException("x"), Delivery.UNKNOWN, FailureClass.LINK);
        is(new ConnectionClosedException("x"), Delivery.UNKNOWN, FailureClass.LINK);
        is(new MalformedMessageException("x"), Delivery.ANSWERED, FailureClass.DATA);
        is(new OverloadException("x"), Delivery.NOT_SENT, FailureClass.BOUND);
        is(new S7Exception("x"), Delivery.UNKNOWN, FailureClass.CONNECTION);
        is(new S7Exception("x", (Delivery) null), Delivery.UNKNOWN, FailureClass.CONNECTION);
        is(new S7PlusErrorException("x", -12), Delivery.ANSWERED, FailureClass.ADDRESS);
        is(new S7PlusErrorException("x", -2), Delivery.ANSWERED, FailureClass.DATA);
        is(new S7PlusErrorException("x", -1), Delivery.ANSWERED, FailureClass.SERVICE);
        is(new S7PlusErrorException("x", -100), Delivery.ANSWERED, FailureClass.ACCESS, InstallerHint.PROTECTION_LEVEL);
        is(new S7PlusErrorException("x", -118), Delivery.ANSWERED, FailureClass.ACCESS, InstallerHint.WRONG_PASSWORD);
        is(new S7PlusErrorException("x", -113), Delivery.ANSWERED, FailureClass.CONNECTION,
                InstallerHint.NO_FREE_CONNECTION);
        is(new ConnectionRefusedException(-1), Delivery.NOT_SENT, FailureClass.CONNECTION,
                InstallerHint.WRONG_RACK_OR_SLOT, InstallerHint.NO_FREE_CONNECTION);
        is(new ConnectionRefusedException(3), Delivery.NOT_SENT, FailureClass.CONNECTION,
                InstallerHint.WRONG_RACK_OR_SLOT);
        is(new ConnectionRefusedException(1), Delivery.NOT_SENT, FailureClass.CONNECTION,
                InstallerHint.NO_FREE_CONNECTION);
    }

    @Test
    void theCodesOfTheCpuGiveHints() {
        is(new S7ItemException("DB1.DBB0", ReturnCode.NOT_FOUND), Delivery.ANSWERED, FailureClass.ADDRESS,
                InstallerHint.BLOCK_MISSING, InstallerHint.OPTIMIZED_BLOCK);
        is(new S7ItemException("MB0", ReturnCode.NOT_FOUND), Delivery.ANSWERED, FailureClass.ADDRESS);
        is(new S7ItemException("MB0", ReturnCode.INVALID_ADDRESS), Delivery.ANSWERED, FailureClass.ADDRESS,
                InstallerHint.OFFSET_PAST_END);
        is(new S7ItemException("MB0", ReturnCode.ACCESS_DENIED), Delivery.ANSWERED, FailureClass.ACCESS,
                InstallerHint.WRITE_PROTECTED);
        is(new S7ItemException("MB0", ReturnCode.HARDWARE_FAULT), Delivery.ANSWERED, FailureClass.SERVICE);
        is(S7ErrorException.ofVariables("x", 0x8104), Delivery.ANSWERED, FailureClass.ACCESS, InstallerHint.PUT_GET_OFF);
        is(S7ErrorException.ofVariables("x", 0x8500), Delivery.ANSWERED, FailureClass.SERVICE);
        is(new S7ErrorException("x", 0x8104), Delivery.ANSWERED, FailureClass.SERVICE);
        is(new S7ErrorException("x", 0xD241), Delivery.ANSWERED, FailureClass.ACCESS, InstallerHint.PROTECTION_LEVEL);
        is(new S7ErrorException("x", 0xD602), Delivery.ANSWERED, FailureClass.ACCESS, InstallerHint.WRONG_PASSWORD);
        is(new S7ErrorException("x", 0xD209), Delivery.ANSWERED, FailureClass.ADDRESS, InstallerHint.BLOCK_MISSING);
    }

    @Test
    void aFailureKeepsItsTypeForAnotherRequest() throws Exception {
        for (S7Exception e : List.of(new S7TimeoutException("a"), new ConnectionClosedException("b"),
                new MalformedMessageException("c"), S7ErrorException.ofVariables("d", 0x8104),
                new S7ItemException("DB1.DBB0", ReturnCode.NOT_FOUND), new S7PlusErrorException("e", -12),
                new S7Exception("f"), new S7SymbolException(S7SymbolException.Reason.TYPE_CHANGED, "g", Delivery.ANSWERED),
                new S7PasswordException(S7PasswordException.Reason.WRONG, "h", Delivery.ANSWERED), certificate())) {
            S7Exception own = Failures.with(e, Delivery.NOT_SENT);
            is(own, Delivery.NOT_SENT, e.failureClass(), e.hints().toArray(InstallerHint[]::new));
            assertThat(own).hasSameClassAs(e).hasMessage(e.getMessage()).hasCause(e);
            assertThat(Failures.with(e, e.delivery())).isSameAs(e);
        }
    }

    private static S7CertificateException certificate() throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        return new S7CertificateException(S7CertificateException.Reason.ANOTHER_THAN_TRUSTED, "i",
                ((X509TrustManager) f.getTrustManagers()[0]).getAcceptedIssuers()[0], "ab", "cd", Delivery.UNKNOWN);
    }

    @Test
    void theTypedReasonsStay() throws Exception {
        S7CertificateException c = (S7CertificateException) Failures.with(certificate(), Delivery.NOT_SENT);
        is(c, Delivery.NOT_SENT, FailureClass.CONNECTION, InstallerHint.CERTIFICATE_NOT_TRUSTED);
        assertThat(c.reason()).isEqualTo(S7CertificateException.Reason.ANOTHER_THAN_TRUSTED);
        assertThat(c.certificate()).isEqualTo(certificate().certificate());
        assertThat(c.sha256()).isEqualTo("ab");
        assertThat(c.expectedSha256()).contains("cd");
        for (S7SymbolException.Reason r : S7SymbolException.Reason.values()) {
            S7SymbolException e = new S7SymbolException(r, "x", Delivery.ANSWERED).withDelivery(Delivery.NOT_SENT);
            assertThat(e.reason()).isEqualTo(r);
            assertThat(e.failureClass()).isEqualTo(FailureClass.ADDRESS);
        }
        for (S7PasswordException.Reason r : S7PasswordException.Reason.values()) {
            S7PasswordException e = new S7PasswordException(r, "x", Delivery.ANSWERED).withDelivery(Delivery.NOT_SENT);
            assertThat(e.reason()).isEqualTo(r);
            assertThat(e.failureClass()).isEqualTo(FailureClass.ACCESS);
        }
        is(new S7PasswordException(S7PasswordException.Reason.MISSING, "x", Delivery.ANSWERED), Delivery.ANSWERED,
                FailureClass.ACCESS, InstallerHint.PASSWORD_MISSING, InstallerHint.PROTECTION_LEVEL);
    }

    @Test
    void aRepeatedRequestIsNotSentOnlyIfNoAttemptWas() {
        S7Exception sent = new ConnectionClosedException("sent");
        S7Exception not = new ConnectionRefusedException(-1);
        assertThat(Failures.afterRetry(sent, not)).isSameAs(sent);
        assertThat(Failures.afterRetry(not, sent)).isSameAs(sent);
        assertThat(Failures.afterRetry(not, not)).isSameAs(not);
    }
}
