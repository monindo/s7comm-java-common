package com.monindo.protocol.s7comm.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.BlockEntry;
import com.monindo.protocol.s7comm.BlockInfo;
import com.monindo.protocol.s7comm.BlockType;
import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.CpuState;
import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.Protection;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.SystemStatusList;
import com.monindo.protocol.s7comm.kb.Kb;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The services besides read and write: our own messages, and what recorded CPUs sent. */
class ServicesTest {

    /** The PDUs of the recorded traffic, in order. */
    private static List<Pdu> recorded() throws IOException {
        List<Pdu> l = new ArrayList<>();
        for (Object o : Kb.array(MiniJson.object(MiniJson.parse(Kb.privateFixture("recorded-vectors.json"))), "vectors")) {
            Map<String, Object> v = MiniJson.object(o);
            if ("DT".equals(v.get("cotp")) && ((String) v.get("hex")).length() > 14) {
                l.add(Pdu.decode(((Cotp.Data) Cotp.decode(S7Data.ofHex(((String) v.get("hex")).substring(8)))).content()));
            }
        }
        return l;
    }

    private static List<UserData> answers(int group, int sub) throws IOException {
        return recorded().stream().filter(p -> p.type() == Pdu.USER_DATA && !UserData.isModeTransition(p))
                .map(UserData::decode).filter(u -> u.kind() == UserData.ANSWER && u.group() == group
                        && u.subfunction() == sub && u.error() == 0 && u.data().length() > 0).toList();
    }

    @Test
    @Requirement({"REQ-SZL-002", "REQ-SZL-003", "REQ-SZL-004", "REQ-SZL-006", "REQ-SZL-007"})
    void statusListsOfRecordedCpus() throws IOException {
        List<UserData> all = answers(UserData.CPU, 1);
        SystemStatusList module = null;
        int states = 0;
        int protections = 0;
        S7Data open = null;
        List<SystemStatusList> components = new ArrayList<>();
        for (UserData u : all) {
            // Lists in several parts: join them, as the client does.
            S7Data whole = open == null ? u.data() : new Writer().octets(open).octets(u.data()).data();
            open = u.more() ? whole : null;
            if (open != null) {
                continue;
            }
            SystemStatusList list;
            try {
                list = StatusLists.decode(whole);
            } catch (MalformedMessageException e) {
                continue; // The recording left the first part of this list out.
            }
            if (list.id() == StatusLists.MODULE && module == null) {
                module = list;
            } else if (list.id() == StatusLists.COMPONENT && !list.records().isEmpty()) {
                components.add(list);
            } else if (list.id() == StatusLists.STATE) {
                assertThat(StatusLists.state(list)).isEqualTo(CpuState.RUN);
                states++;
            } else if ((list.id() == StatusLists.PROTECTION || list.id() == StatusLists.PROTECTION_OLD)
                    && list.index() == 4 && !list.records().isEmpty()) {
                assertThat(StatusLists.protection(list).selectorLevel()).isBetween(1, 3);
                protections++;
            }
        }
        assertThat(states).isPositive();
        assertThat(protections).isPositive();
        CpuIdentity id = StatusLists.identity(module, components.get(0));
        assertThat(id.orderNumber()).isEqualTo("6ES7 315-2EH14-0AB0");
        assertThat(id.firmware()).isEqualTo("3.2.7");
        assertThat(id.moduleType()).isEqualTo("CPU 315-2 PN/DP");
        assertThat(id.moduleName()).isEqualTo("PLC_1");
    }

    @Test
    @Requirement({"REQ-CLK-001", "REQ-CLK-002", "REQ-BLK-001", "REQ-BLK-002", "REQ-BLK-003", "REQ-BLK-004"})
    void clockAndBlocksOfRecordedCpus() throws IOException {
        assertThat(answers(UserData.CLOCK, 1)).isNotEmpty()
                .allSatisfy(u -> assertThat(Bcd.clock(u.data()).getYear()).isBetween(2000, 2020));
        assertThat(answers(UserData.BLOCKS, Blocks.COUNT)).isNotEmpty()
                .allSatisfy(u -> assertThat(Blocks.counts(u.data())).isNotEmpty());
        assertThat(answers(UserData.BLOCKS, Blocks.LIST)).isNotEmpty()
                .allSatisfy(u -> assertThat(Blocks.list(BlockType.DB, u.data())).isNotEmpty());
        assertThat(answers(UserData.BLOCKS, Blocks.INFO)).isNotEmpty().allSatisfy(u -> {
            BlockInfo i = Blocks.info(BlockType.DB, u.data());
            assertThat(i.codeChanged().getYear()).isBetween(1990, 2017);
            assertThat(i.loadMemory()).isBetween(20L, 100_000L);
        });
    }

    @Test
    @Requirement({"REQ-UPL-001", "REQ-CTL-001", "REQ-CTL-002"})
    void uploadAndControlOfRecordedCpus() throws IOException {
        List<Pdu> all = recorded();
        int uploads = 0;
        List<Control.Action> actions = new ArrayList<>();
        for (Pdu p : all) {
            if (p.type() == Pdu.ACK_DATA && p.error() == 0 && p.function() == Pdu.START_UPLOAD) {
                assertThat(Blocks.started(p)).isEqualTo(new Blocks.Started(7, 216));
                uploads++;
            } else if (p.type() == Pdu.ACK_DATA && p.error() == 0 && p.function() == Pdu.UPLOAD) {
                Blocks.Part part = Blocks.part(p);
                assertThat(part.data().length()).isEqualTo(216);
                assertThat(part.data().hex()).startsWith("7070");
                assertThat(part.more()).isFalse();
            } else if (p.type() == Pdu.JOB && (p.function() == Pdu.STOP || p.function() == Pdu.PROGRAM_INVOCATION)) {
                actions.add(Control.action(p));
                Pdu ours = switch (Control.action(p)) {
                    case STOP -> Control.stop();
                    case WARM_RESTART -> Control.start(false);
                    case COLD_RESTART -> Control.start(true);
                    case OTHER -> null;
                };
                if (ours != null) {
                    assertThat(ours.parameters()).isEqualTo(p.parameters());
                }
            }
        }
        assertThat(uploads).isPositive();
        assertThat(actions).contains(Control.Action.STOP, Control.Action.COLD_RESTART, Control.Action.OTHER);
        assertThat(all).anyMatch(p -> p.parameters().equals(Blocks.startUpload(BlockType.SDB, 0).parameters()))
                .anyMatch(p -> p.parameters().equals(Blocks.upload(Pdu.UPLOAD, 7).parameters()))
                .anyMatch(p -> p.parameters().equals(Blocks.upload(Pdu.END_UPLOAD, 7).parameters()));
    }

    @Test
    @Requirement("REQ-PWD-001")
    void password() throws IOException {
        // The recorded password decodes to printable text, and encodes to the same octets.
        S7Data sent = recorded().stream().filter(p -> p.type() == Pdu.USER_DATA && !UserData.isModeTransition(p))
                .map(UserData::decode).filter(u -> u.group() == UserData.SECURITY && u.kind() == UserData.REQUEST)
                .findFirst().orElseThrow().data();
        char[] plain = new char[8];
        for (int i = 0; i < 8; i++) {
            plain[i] = (char) (sent.unsigned(i, 1) ^ 0x55 ^ (i < 2 ? 0 : sent.unsigned(i - 2, 1)));
        }
        assertThat(new String(plain)).matches("[ -~]{8}");
        assertThat(Control.password(new String(plain).stripTrailing().toCharArray())).isEqualTo(sent);
    }

    @Test
    void ourOwnListsReadBack() {
        CpuIdentity id = new CpuIdentity("6ES7 000-0AA00-0AA0", "1.2.3", "station", "cpu", "type", "S 1", "text");
        assertThat(StatusLists.identity(StatusLists.decode(StatusLists.encode(StatusLists.module(id))),
                StatusLists.decode(StatusLists.encode(StatusLists.component(id))))).isEqualTo(id);
        for (CpuState s : CpuState.values()) {
            assertThat(StatusLists.state(StatusLists.state(s))).isEqualTo(s == CpuState.UNKNOWN ? CpuState.STOP : s);
        }
        assertThat(StatusLists.protection(new SystemStatusList(0x0232, 4,
                List.of(S7Data.ofHex("000400010002000300040001"))))).isEqualTo(new Protection(1, 2, 3, 4, 1));
        assertThat(StatusLists.encode(new SystemStatusList(1, 2, List.of())).hex()).isEqualTo("0001000200000000");
        assertThatThrownBy(() -> StatusLists.state(new SystemStatusList(1, 2, List.of())))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> StatusLists.decode(S7Data.ofHex("001100000000ffff")))
                .isInstanceOf(MalformedMessageException.class);
        LocalDateTime t = LocalDateTime.of(1999, 2, 28, 23, 59, 58, 7_000_000);
        assertThat(Bcd.clock(Bcd.clock(t))).isEqualTo(t);
        assertThat(Bcd.clock(Bcd.clock(t.plusYears(20)))).isEqualTo(t.plusYears(20));
        assertThatThrownBy(() -> Bcd.clock(S7Data.ofHex("0019"))).isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void ourOwnBlocksReadBack() {
        BlockEntry e = new BlockEntry(BlockType.DB, 1, 1, 5);
        LocalDateTime t = LocalDateTime.of(2020, 1, 2, 3, 4, 5, 6_000_000);
        BlockInfo i = new BlockInfo(e, 100, 64, 2, true, t, t.plusDays(1), "me", "fam", "name", "1.2", 0xABCD);
        assertThat(Blocks.info(BlockType.DB, Blocks.info(i))).isEqualTo(i);
        assertThat(Blocks.info(i).length()).isEqualTo(78);
        assertThat(Blocks.list(BlockType.DB, Blocks.list(List.of(e)))).containsExactly(e);
        assertThat(Blocks.counts(Blocks.counts(Map.of(BlockType.DB, 3)))).containsEntry(BlockType.DB, 3)
                .containsEntry(BlockType.OB, 0);
        // A count of a type that has no name here does not hide the other counts.
        assertThat(Blocks.counts(S7Data.ofHex("303900023041000330380001"))).containsOnly(Map.entry(BlockType.DB, 3),
                Map.entry(BlockType.OB, 1));
        assertThatThrownBy(() -> Blocks.counts(S7Data.ofHex("304100"))).isInstanceOf(MalformedMessageException.class);
        assertThat(Blocks.listRequest(Blocks.listRequest(BlockType.FC))).isEqualTo(BlockType.FC);
        assertThat(Blocks.infoRequest(Blocks.infoRequest(BlockType.FB, 65_535)))
                .isEqualTo(new BlockEntry(BlockType.FB, 65_535, 0, 0));
        for (String bad : List.of("3041", "3041393939393941", "30413030303a3141")) {
            assertThatThrownBy(() -> Blocks.infoRequest(S7Data.ofHex(bad))).isInstanceOf(MalformedMessageException.class);
        }
        assertThatThrownBy(() -> Blocks.listRequest(S7Data.ofHex("30"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> Blocks.info(BlockType.DB, new Writer().octets(Blocks.info(i).slice(0, 22))
                .u32(0xFFFFFFFFL).octets(Blocks.info(i).slice(26, 52)).data())).isInstanceOf(MalformedMessageException.class);
    }

    /** The announced size is informative: only the identifier is needed to go on. */
    @Test
    @Requirement("REQ-UPL-003")
    void anUploadStartsWithoutAReadableSize() {
        Pdu job = Blocks.startUpload(BlockType.DB, 1);
        for (String answer : new String[] {"1d00000000000001", "1d00000000000001000000" + "3032313430", "1d0000000000000107",
                "1d000000000000010241" + "42"}) {
            assertThat(Blocks.started(job.answer(0, S7Data.ofHex(answer), S7Data.empty())))
                    .isEqualTo(new Blocks.Started(1, -1));
        }
        assertThat(Blocks.started(job.answer(0, S7Data.ofHex("1d00000000000001023132"), S7Data.empty())))
                .isEqualTo(new Blocks.Started(1, 12));
    }
}
