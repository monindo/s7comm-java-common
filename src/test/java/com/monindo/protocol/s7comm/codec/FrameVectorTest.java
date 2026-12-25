package com.monindo.protocol.s7comm.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.kb.Kb;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Every frame that a CPU or a server sent decodes, and encodes again to the same octets. */
class FrameVectorTest {

    static final Map<String, Integer> TYPES = Map.of("job", 1, "ack", 2, "ack_data", 3, "userdata", 7);

    @Test
    @Requirement({"REQ-TPKT-001", "REQ-COTP-001", "REQ-COTP-005", "REQ-PDU-001", "REQ-PDU-002", "REQ-UD-001",
            "REQ-UD-002"})
    void framesOfTheLab() {
        assertThat(check(Kb.array(Kb.object("regression/frame-vectors.json"), "vectors"))).isGreaterThan(150);
    }

    @Test
    @Requirement({"REQ-PDU-001", "REQ-UD-001", "REQ-UD-003", "REQ-UD-006", "REQ-ITEM-001", "REQ-READ-002",
            "REQ-WRITE-001"})
    void framesOfRecordedCpus() throws IOException {
        Map<String, Object> doc = MiniJson.object(MiniJson.parse(Kb.privateFixture("recorded-vectors.json")));
        assertThat(check(Kb.array(doc, "vectors"))).isGreaterThan(2_300);
    }

    private static int check(List<Object> vectors) {
        int checked = 0;
        for (Object o : vectors) {
            Map<String, Object> v = MiniJson.object(o);
            Map<String, Object> s7 = MiniJson.object(v.get("s7"));
            if (!Boolean.TRUE.equals(v.get("valid")) || !"DT".equals(v.get("cotp")) && !"CR".equals(v.get("cotp"))
                    && !"CC".equals(v.get("cotp"))) {
                continue;
            }
            String id = (String) v.get("id");
            S7Data packet = S7Data.ofHex(((String) v.get("hex")).substring(8));
            if ("DT".equals(v.get("cotp")) && packet.unsigned(0, 1) != 2) {
                // One server puts its answer inside the COTP header. Class 0 has a header of 2 octets.
                assertThatThrownBy(() -> Cotp.decode(packet)).as(id)
                        .isInstanceOf(MalformedMessageException.class);
                continue;
            }
            Cotp tpdu = Cotp.decode(packet);
            if (tpdu instanceof Cotp.Data d) {
                assertThat(d.encode()).as(id).isEqualTo(packet);
                if (d.last() && s7.get("type") != null && TYPES.containsKey(s7.get("type"))) {
                    pdu(id, d.content(), s7);
                }
            } else {
                assertThat(Cotp.decode(tpdu.encode())).as(id).isEqualTo(tpdu);
            }
            checked++;
        }
        return checked;
    }

    private static void pdu(String id, S7Data message, Map<String, Object> s7) {
        Pdu pdu = Pdu.decode(message);
        assertThat(pdu.encode()).as(id).isEqualTo(message);
        assertThat(pdu.length()).as(id).isEqualTo(message.length());
        assertThat(pdu.type()).as(id).isEqualTo(TYPES.get((String) s7.get("type")));
        assertThat((long) pdu.reference()).as(id).isEqualTo(((Number) s7.get("ref")).longValue());
        assertThat(pdu.parameters().hex()).as(id).isEqualTo(s7.get("param_hex"));
        if (pdu.type() == Pdu.USER_DATA && !UserData.isModeTransition(pdu)) {
            UserData u = UserData.decode(pdu);
            assertThat((long) u.group()).as(id).isEqualTo(((Number) s7.get("group")).longValue());
            assertThat((long) u.subfunction()).as(id).isEqualTo(((Number) s7.get("sub")).longValue());
            if (u.kind() == UserData.REQUEST && pdu.parameters().length() == 8
                    && u.sequence() == 0 && u.data().length() % 2 == 0) {
                assertThat(u.pdu(pdu.reference()).encode()).as(id).isEqualTo(message);
            }
        }
        if (pdu.type() == Pdu.JOB && (pdu.function() == Pdu.READ || pdu.function() == Pdu.WRITE)) {
            if (pdu.parameters().unsigned(1, 1) == 0) { // The lab asks for no variable on purpose.
                assertThatThrownBy(() -> Variables.items(pdu)).as(id)
                        .isInstanceOf(MalformedMessageException.class);
                return;
            }
            List<Item> items = Variables.items(pdu);
            boolean known = items.stream().allMatch(i -> i.size() != 0);
            if (pdu.function() == Pdu.READ && known) {
                assertThat(Variables.read(items).withReference(pdu.reference()).encode()).as(id).isEqualTo(message);
            }
            if (pdu.function() == Pdu.WRITE && known) {
                for (DataItem d : Variables.values(pdu, items.size())) {
                    assertThat(d.code().code()).as(id).isZero();
                }
            }
        }
        if (pdu.function() == Pdu.SETUP) {
            assertThat(Setup.decode(pdu.parameters()).encode()).as(id).isEqualTo(pdu.parameters());
        }
    }

    @Test
    @Requirement({"REQ-ROB-001", "SEC-PKT-001", "SEC-INPUT-001"})
    void inputsThatStoppedOtherServersGiveATypedFailureAtMost() {
        for (Object o : Kb.array(Kb.object("regression/fuzz-cases.json"), "cases")) {
            String hex = (String) MiniJson.object(o).get("hex");
            try {
                Cotp tpdu = Cotp.decode(S7Data.ofHex(hex.substring(Math.min(8, hex.length()))));
                if (tpdu instanceof Cotp.Data d) {
                    decodeAll(d.content());
                }
            } catch (MalformedMessageException e) {
                assertThat(e.getMessage()).isNotBlank();
            }
        }
    }

    /** Runs every decoder that a message can reach. */
    static void decodeAll(S7Data message) {
        Pdu pdu = Pdu.decode(message);
        if (pdu.type() == Pdu.USER_DATA) {
            UserData u = UserData.decode(pdu);
            for (Runnable r : List.<Runnable>of(() -> StatusLists.decode(u.data()), () -> Bcd.clock(u.data()),
                    () -> Blocks.counts(u.data()), () -> Blocks.listRequest(u.data()),
                    () -> Blocks.infoRequest(u.data()),
                    () -> Blocks.info(com.monindo.protocol.s7comm.BlockType.DB, u.data()),
                    () -> Blocks.list(com.monindo.protocol.s7comm.BlockType.DB, u.data()))) {
                attempt(r);
            }
            return;
        }
        for (Runnable r : List.<Runnable>of(() -> Setup.decode(pdu.parameters()),
                () -> Variables.values(pdu, Variables.items(pdu).size()),
                () -> Variables.readResult(pdu, List.of(new Item(2, 4, 1, 0x84, 0))),
                () -> Variables.writeResult(pdu, 1), () -> Blocks.started(pdu), () -> Blocks.part(pdu),
                () -> Control.action(pdu))) {
            attempt(r);
        }
    }

    private static void attempt(Runnable r) {
        try {
            r.run();
        } catch (MalformedMessageException e) {
            assertThat(e.getMessage()).isNotBlank();
        }
    }
}
