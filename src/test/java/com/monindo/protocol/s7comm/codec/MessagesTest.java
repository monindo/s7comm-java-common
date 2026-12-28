package com.monindo.protocol.s7comm.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7Address;
import com.monindo.protocol.s7comm.S7Area;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.Size;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class MessagesTest {

    private static void malformed(ThrowingCallable c) {
        assertThatThrownBy(c).isInstanceOf(MalformedMessageException.class);
    }

    private static S7Data hex(String s) {
        return S7Data.ofHex(s.replace(" ", ""));
    }

    @Test
    @Requirement({"REQ-COTP-001", "REQ-COTP-002", "REQ-COTP-004", "REQ-COTP-007", "REQ-COTP-008"})
    void connectionRequestConfirmAndRefusal() {
        var cr = new Cotp.Connect(false, 0, 0x1234, Cotp.TPDU_1024, hex("0100"), hex("0102"));
        assertThat(cr.encode().hex()).isEqualTo("11e00000123400c0010ac1020100c2020102");
        assertThat(cr.maxTpdu()).isEqualTo(1024);
        // Parameters in another order, with an unknown one, and none at all.
        assertThat(Cotp.decode(hex("15 d0 1234 0001 00 c2020102 c6027777 c1020100 c0010a")))
                .isEqualTo(new Cotp.Connect(true, 0x1234, 1, 10, hex("0100"), hex("0102")));
        assertThat(((Cotp.Connect) Cotp.decode(hex("06 d0 1234 0001 00"))).maxTpdu()).isEqualTo(65_531);
        assertThat(Cotp.decode(hex("06 80 1234 0000 03"))).isEqualTo(new Cotp.Disconnect(0x1234, 0, 3));
        assertThat(new Cotp.Disconnect(1, 2, 3).encode().hex()).isEqualTo("06800001000203");
        for (String bad : List.of("", "ff", "00", "02f0", "03f08000", "06e000000001", "06e00000000110", "0530000000",
                "09e00000000100c0ff0a", "09e00000000100c0010e", "0ae00000000100c0020a0a")) {
            malformed(() -> Cotp.decode(S7Data.ofHex(bad)));
        }
    }

    @Test
    @Requirement({"REQ-COTP-005", "REQ-COTP-006", "REQ-COTP-007", "SEC-RES-001"})
    void messagesInSeveralTpdus() {
        S7Data message = S7Data.of(new byte[300]);
        List<S7Data> parts = Cotp.split(message, 128);
        assertThat(parts).hasSize(3).allMatch(p -> p.length() <= 128);
        var joiner = new Cotp.Joiner(300);
        assertThat(joiner.add(new Cotp.Data(false, S7Data.empty()))).isNull();
        assertThat(joiner.add((Cotp.Data) Cotp.decode(parts.get(0)))).isNull();
        assertThat(joiner.add(new Cotp.Data(false, S7Data.empty()))).isNull();
        assertThat(joiner.add((Cotp.Data) Cotp.decode(parts.get(1)))).isNull();
        assertThat(joiner.add((Cotp.Data) Cotp.decode(parts.get(2)))).isEqualTo(message);
        assertThat(joiner.add(new Cotp.Data(true, hex("01")))).isEqualTo(hex("01"));
        malformed(() -> joiner.add(new Cotp.Data(true, S7Data.of(new byte[301]))));
        joiner.add(new Cotp.Data(false, message));
        malformed(() -> joiner.add(new Cotp.Data(true, hex("01"))));
        assertThat(Cotp.split(S7Data.empty(), 128)).containsExactly(hex("02f080"));
    }

    @Test
    @Requirement({"REQ-PDU-001", "REQ-PDU-002", "REQ-PDU-004", "REQ-SET-001"})
    void headerAndSetup() {
        Pdu setup = Pdu.job(new Setup(1, 1, 480).encode(), S7Data.empty()).withReference(1);
        assertThat(setup.encode()).isEqualTo(hex("32010000 0001 0008 0000 f0000001000101e0"));
        assertThat(Pdu.decode(setup.encode())).isEqualTo(setup);
        assertThat(Pdu.decode(hex("32020000 0001 0000 0000 8104")).error()).isEqualTo(0x8104);
        assertThat(Pdu.decode(hex("32020000 0001 0000 0000 8104")).function()).isEqualTo(-1);
        assertThatThrownBy(() -> Pdu.decode(hex("72010000"))).hasMessageContaining("S7comm-plus");
        for (String bad : List.of("33", "32", "3204000000010000 0000", "3201000000010001 0000", "3201000000010000 000000")) {
            malformed(() -> Pdu.decode(hex(bad)));
        }
        malformed(() -> Setup.decode(hex("f00000010001000000")));
        malformed(() -> Setup.decode(hex("f100000100010000")));
        malformed(() -> Setup.decode(hex("f00000010001")));
    }

    @Test
    @Requirement({"REQ-ITEM-001", "REQ-ITEM-002", "REQ-ITEM-003", "REQ-ITEM-004", "REQ-READ-009"})
    void items() {
        String[][] cases = {{"DB1.DBD300:REAL", "120a1002000400018400 0960"}, {"DB1.DBX0.3", "120a10010001000184000003"},
            {"M10.0", "120a10010001000083000050"}, {"T5", "120a101d000100001d000005"},
            {"C0:COUNTER[2]", "120a101c000200001c000000"}, {"DB1.DBX0.3:BOOL[8]", "120a10020002000184000000"}};
        for (String[] c : cases) {
            Item item = Item.of(S7Address.parse(c[0]));
            Writer w = new Writer();
            item.encode(w);
            assertThat(w.data()).as(c[0]).isEqualTo(hex(c[1]));
            assertThat(Item.decode(new Reader(w.data()))).isEqualTo(item);
        }
        assertThat(new Item(6, 3, 0, 0, 0).valueOctets()).isEqualTo(12);
        assertThat(new Item(15, 1, 0, 0, 0).valueOctets()).isEqualTo(8);
        assertThat(new Item(4, 1, 0, 0, 0).valueOctets()).isEqualTo(2);
        assertThat(new Item(99, 1, 0, 0, 0).valueOctets()).isEqualTo(-1);
        // A block read item of an odd length has a fill octet. It does not hide the item after it.
        Pdu job = Pdu.job(hex("0402 1207b0010400010010 00 120a10020001000184000000"), S7Data.empty());
        assertThat(Variables.items(job)).extracting(Item::octets).containsExactly(9, 12);
        malformed(() -> Variables.items(Pdu.job(hex("0400"), S7Data.empty())));
        malformed(() -> Variables.items(Pdu.job(hex("0415"), S7Data.empty())));
        malformed(() -> Variables.items(Pdu.job(hex("0401 120a10020001000184000000 00"), S7Data.empty())));
    }

    @Test
    @Requirement({"REQ-READ-002", "REQ-READ-003", "REQ-READ-004", "REQ-READ-005", "REQ-READ-006", "REQ-READ-010"})
    void readAnswers() {
        List<Item> items = List.of(Item.octets(S7Area.DATA_BLOCK, 1, 0, 3), Item.octets(S7Area.DATA_BLOCK, 9, 0, 2),
                new Item(Item.BIT, 1, 1, 0x84, 0));
        Pdu job = Variables.read(items).withReference(7);
        Pdu answer = Variables.readAnswer(job, List.of(DataItem.success(items.get(0), hex("010203")),
                DataItem.failure(ReturnCode.NOT_FOUND), DataItem.success(items.get(2), hex("01"))));
        assertThat(answer.encode()).isEqualTo(hex("32030000 0007 0002 0011 0000 0403 ff040018 01020300 0a000000 ff030001 01"));
        assertThat(Variables.readResult(answer, items)).extracting(v -> v.data().hex())
                .containsExactly("010203", "", "01");
        // A failed item with a length and no octets.
        Pdu odd = job.answer(0, hex("0403"), hex("ff040018 01020300 0a000004 ff030001 01"));
        assertThat(Variables.readResult(odd, items)).extracting(DataItem::code)
                .containsExactly(ReturnCode.SUCCESS, ReturnCode.NOT_FOUND, ReturnCode.SUCCESS);
        // REAL and octet strings count octets.
        assertThat(Variables.readResult(job.answer(0, hex("0401"), hex("ff070004 01020304")),
                List.of(Item.octets(S7Area.MARKERS, 0, 0, 4)))).hasSize(1);
        // The answer has the transport size of the element size: CHAR, WORD, INT, DWORD, DINT, REAL, two of each.
        List<Item> sizes = java.util.stream.IntStream.of(3, 4, 5, 6, 7, 8).mapToObj(e -> new Item(e, 2, 1, 0x84, 0)).toList();
        Pdu all = Variables.readAnswer(Variables.read(sizes), sizes.stream()
                .map(i -> DataItem.success(i, S7Data.of(new byte[i.valueOctets()]))).toList());
        assertThat(all.data()).isEqualTo(hex("ff090002 0000 ff040020 00000000 ff050020 00000000"
                + "ff040040 0000000000000000 ff040040 0000000000000000 ff070008 0000000000000000"));
        assertThat(Variables.readResult(all, sizes)).extracting(DataItem::size).containsExactly(DataItem.OCTET_STRING,
                DataItem.BYTE, DataItem.INTEGER, DataItem.BYTE, DataItem.BYTE, DataItem.REAL);
        // A request keeps the size that every device takes.
        assertThat(DataItem.request(sizes.get(5), hex("00000000")).size()).isEqualTo(DataItem.BYTE);
        assertThat(Variables.readResult(job.answer(0, hex("0401"), hex("ff060004 01020304")),
                List.of(Item.octets(S7Area.MARKERS, 0, 0, 4))).get(0).size()).isEqualTo(DataItem.DINTEGER);
        for (String[] bad : new String[][] {{"0402", "ff040018 01020300 0a000000"}, {"0503", ""}, {"0403", "ff040018 0102"},
            {"0403", "ff040010 0102 0a000000 ff030001 01"}, {"0403", "ff040018 01020300 0a000000 ff030001 01 0000"},
            {"0403", "ff0b0018 01020300 0a000000 ff030001 01"}}) {
            malformed(() -> Variables.readResult(job.answer(0, hex(bad[0]), hex(bad[1])), items));
        }
    }

    @Test
    @Requirement({"REQ-WRITE-001", "REQ-WRITE-002"})
    void writes() {
        List<Item> items = List.of(Item.octets(S7Area.DATA_BLOCK, 1, 0, 1), new Item(0x1C, 1, 0, 0x1C, 5));
        Pdu job = Variables.write(items, List.of(hex("07"), hex("0123")));
        assertThat(job.data()).isEqualTo(hex("00040008 0700 00090002 0123"));
        assertThat(Variables.values(job, 2)).extracting(DataItem::data).containsExactly(hex("07"), hex("0123"));
        Pdu answer = Variables.writeAnswer(job, List.of(ReturnCode.SUCCESS, ReturnCode.ACCESS_DENIED));
        assertThat(Variables.writeResult(answer, 2)).containsExactly(ReturnCode.SUCCESS, ReturnCode.ACCESS_DENIED);
        malformed(() -> Variables.writeResult(answer, 1));
        malformed(() -> Variables.writeResult(job.answer(0, hex("0502"), hex("ff")), 2));
    }

    @Test
    @Requirement({"REQ-UD-001", "REQ-UD-002", "REQ-UD-003", "REQ-UD-005"})
    void userData() {
        UserData request = UserData.request(UserData.CPU, 1, hex("00110000"));
        assertThat(request.pdu(2).encode())
                .isEqualTo(hex("32070000 0002 0008 0008 0001120411440100 ff090004 00110000"));
        UserData first = request.answer(5, hex("0102"), true);
        assertThat(UserData.decode(first.pdu(2))).isEqualTo(first);
        UserData next = UserData.decode(first.next(3));
        assertThat(next.sequence()).isEqualTo(5);
        assertThat(first.next(3).parameters().hex()).isEqualTo("000112081244010500000000");
        assertThat(first.next(3).data().hex()).isEqualTo("0a000000");
        // The sequence number does not choose the form: the next part of an answer with 0 is no first request.
        assertThat(request.answer(0, hex("0102"), true).next(3).parameters().hex()).isEqualTo("000112081244010000000000");
        UserData refused = UserData.decode(request.refuse(0xD401).pdu(2));
        assertThat(refused.error()).isEqualTo(0xD401);
        assertThat(refused.code()).isEqualTo(ReturnCode.NOT_FOUND);
        assertThat(UserData.decode(new Pdu(7, 0, 0, hex("0001120411440100"), S7Data.empty())).data().length()).isZero();
        Pdu mode = new Pdu(7, 0, 0, hex("0100101000000200"), S7Data.empty());
        assertThat(UserData.isModeTransition(mode)).isTrue();
        malformed(() -> UserData.decode(mode));
        malformed(() -> UserData.decode(new Pdu(7, 0, 0, hex("0001120511440100"), S7Data.empty())));
        malformed(() -> UserData.decode(new Pdu(7, 0, 0, hex("000112051144010000"), S7Data.empty())));
        malformed(() -> UserData.decode(new Pdu(7, 0, 0, hex("0001120411440100"), hex("ff0900010100"
                + "00"))));
    }

    @Property(tries = 5_000)
    @Requirement({"REQ-ROB-001", "SEC-PKT-001", "SEC-INPUT-001", "SEC-INPUT-002"})
    void anyOctetsGiveAMessageOrATypedFailure(@ForAll @Size(max = 60) byte[] octets, @ForAll boolean header) {
        byte[] b = octets;
        if (header && b.length >= 10) { // Lengths that fit reach the decoders of the content.
            b = b.clone();
            b[0] = 0x32;
            b[1] = new byte[] {1, 2, 3, 7}[b[1] & 3];
            int body = b.length - (b[1] == 2 || b[1] == 3 ? 12 : 10);
            int params = body <= 0 ? 0 : (b[7] & 0xFF) % (body + 1);
            b[6] = 0;
            b[7] = (byte) params;
            b[8] = 0;
            b[9] = (byte) (body - params);
        }
        try {
            FrameVectorTest.decodeAll(S7Data.of(b));
        } catch (MalformedMessageException e) {
            assertThat(e.getMessage()).isNotBlank();
        }
        try {
            Cotp.decode(S7Data.of(octets));
        } catch (MalformedMessageException e) {
            assertThat(e.getMessage()).isNotBlank();
        }
    }

    @Test
    void passwordRules() {
        assertThatIllegalArgumentException().isThrownBy(() -> Control.password("".toCharArray()));
        assertThatIllegalArgumentException().isThrownBy(() -> Control.password("123456789".toCharArray()));
        assertThatIllegalArgumentException().isThrownBy(() -> Control.password("€".toCharArray()));
    }

    @Test
    @Requirement({"REQ-ITEM-004", "REQ-CYC-001", "REQ-CYC-002", "REQ-CYC-003", "REQ-CYC-004", "REQ-CYC-005"})
    void rangesAndSubscriptions() {
        List<Range> ranges = List.of(new Range(2, 74, 108), new Range(4, 76, 404));
        Item item = Item.ranges(ranges);
        S7Data encoded = Variables.read(List.of(item)).parameters();
        assertThat(encoded).isEqualTo(hex("0401 120cb002 02004a006c 04004c0194"));
        assertThat(Variables.items(Pdu.job(encoded, S7Data.empty()))).containsExactly(item);
        assertThat(item.octets()).isEqualTo(14);
        assertThat(item.valueOctets()).isEqualTo(8);
        for (String wrong : List.of("0401 1202b000", "0401 1206b001 02004a00", "0401 1208b001 02004a006c 00")) {
            assertThat(Variables.items(Pdu.job(hex(wrong), S7Data.empty())).get(0).valueOctets()).isEqualTo(-1);
        }
        List<Range.Value> mixed = List.of(new Range.Value(Range.UNCHANGED, S7Data.empty()),
                new Range.Value(ReturnCode.SUCCESS, hex("01020304")));
        assertThat(Range.encode(mixed)).isEqualTo(hex("fe ff01020304"));
        assertThat(Range.decode(ranges, hex("fe ff01020304"))).isEqualTo(mixed);
        malformed(() -> Range.decode(ranges, hex("fe ff010203")));
        malformed(() -> Range.decode(ranges, hex("fe fe 00")));

        Cyclic request = Cyclic.every(java.time.Duration.ofSeconds(2), List.of(item));
        assertThat(request.encode()).isEqualTo(hex("0001 00 14 120cb002 02004a006c 04004c0194"));
        assertThat(Cyclic.decode(request.encode())).isEqualTo(request);
        assertThat(Cyclic.decode(hex("0001 01 02 1207b001 0500510172")).interval()).hasSeconds(2);
        for (long[] c : new long[][] {{1, 100}, {101, 200}, {25_500, 25_500}, {25_501, 26_000}, {255_001, 260_000},
            {2_550_000, 2_550_000}}) {
            assertThat(Cyclic.every(java.time.Duration.ofMillis(c[0]), List.of(item)).interval()).hasMillis(c[1]);
        }
        for (long ms : new long[] {0, 2_550_001}) {
            org.assertj.core.api.Assertions.assertThatIllegalArgumentException().isThrownBy(
                    () -> Cyclic.every(java.time.Duration.ofMillis(ms), List.of(item)));
        }
        malformed(() -> Cyclic.decode(hex("0001 03 01 1207b001 0500510172")));
        malformed(() -> Cyclic.decode(hex("0001 01 00 1207b001 0500510172")));
        malformed(() -> Cyclic.decode(hex("0000 01 01")));
        malformed(() -> Cyclic.ended(hex("05")));
        assertThat(Cyclic.ended(Cyclic.end(7))).isEqualTo(7);

        S7Data values = Cyclic.values(List.of(DataItem.success(item, Range.encode(mixed))));
        assertThat(values).isEqualTo(hex("0001 ff090006 feff01020304"));
        assertThat(Cyclic.values(ranges, values)).isEqualTo(mixed);
        assertThat(Cyclic.values(ranges, hex("0001 0a000000"))).extracting(Range.Value::code)
                .containsOnly(ReturnCode.NOT_FOUND);
        malformed(() -> Cyclic.values(ranges, hex("0002 0a000000")));
        malformed(() -> Cyclic.values(ranges, hex("0001 0a000000 00")));
        Pdu later = UserData.indication(3, Cyclic.CHANGES, values).pdu(0);
        assertThat(later.parameters()).isEqualTo(hex("000112 08 12 02 05 03 00 00 0000"));
        assertThat(UserData.decode(later).kind()).isEqualTo(UserData.INDICATION);
    }
}
