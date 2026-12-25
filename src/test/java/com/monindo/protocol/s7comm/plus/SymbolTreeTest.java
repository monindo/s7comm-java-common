package com.monindo.protocol.s7comm.plus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7Type;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Names of variables, and the ids that they lead to. */
class SymbolTreeTest {

    private static TypeMember member(String name, long id, S7Type type, int length, long structure, int... bounds) {
        List<TypeMember.Dimension> d = new ArrayList<>();
        long count = 1;
        for (int i = 0; i < bounds.length; i += 2) {
            d.add(0, new TypeMember.Dimension(bounds[i], bounds[i + 1]));
            count *= bounds[i + 1];
        }
        int form = structure != 0 ? d.isEmpty() ? 12 : d.size() == 1 ? 13 : 14 : d.isEmpty() ? length > 0 ? 9 : 8
                : d.size() == 1 ? 10 : 11;
        return new TypeMember(name, id, 0, type == null ? PlusTypes.STRUCT : PlusTypes.code(type), form << 12 | 0xAC0, 0,
                length, 2 * id, 2 * id, d, d.isEmpty() ? 0 : count, structure);
    }

    static List<TypeMember> motor() {
        return List.of(member("speed", 9, S7Type.INT, 0, 0), member("name", 10, S7Type.STRING, 20, 0),
                member("last", 11, null, 0, 3), member("grid", 12, S7Type.BOOL, 0, 0, 0, 3, 0, 10),
                member("temps", 13, S7Type.REAL, 0, 0, -2, 5), member("cells", 14, null, 0, 3, 1, 2, 1, 3));
    }

    private static final SymbolTree TREE = new SymbolTree(
            List.of(new SymbolTree.Root("Line 1", 100, 1), new SymbolTree.Root("", 82, 4)),
            Map.of(1L, List.of(member("motor", 9, null, 0, 2, 1, 3)), 2L, motor(), 3L,
                    List.of(member("at", 9, S7Type.DINT, 0, 0)), 4L, List.of(member("Start", 9, S7Type.BOOL, 0, 0))));

    @Test
    void typesAndNamesComeBack() {
        PlusObject o = new PlusObject(1, Ids.CLASS_TYPE, Map.of(), motor(), List.of());
        Writer w = new Writer();
        o.encode(w);
        assertThat(PlusObject.decodeAll(new Reader(w.data()))).containsExactly(o);
    }

    @Test
    @Requirement({"REQ-PLUS-015"})
    void namesLeadToIds() {
        assertThat(TREE.find("\"Line 1\".motor[2].speed").address(0).ids()).containsExactly(9L, 1L, 1L, 9L);
        assertThat(TREE.find("Line 1.motor[3].last.at").address(0).ids()).containsExactly(9L, 2L, 1L, 11L, 9L);
        assertThat(TREE.find("Line 1.motor[1].temps[-2]").address(0).ids()).containsExactly(9L, 0L, 1L, 13L, 0L);
        // Rows of 10 bits start each at a multiple of 8: the second one at 16.
        assertThat(TREE.find("Line 1.motor[1].grid[1,2]").address(0).ids()).containsExactly(9L, 0L, 1L, 12L, 18L);
        assertThat(TREE.find("Line 1.motor[1].cells[2,3].at").address(0).ids()).containsExactly(9L, 0L, 1L, 14L, 5L, 1L, 9L);
        assertThat(TREE.find("Start").address(0)).isEqualTo(ItemAddress.of(82, List.of(9L)));
        SymbolTree.Variable grid = TREE.find("Line 1.motor[1].grid");
        assertThat(grid.count()).isEqualTo(30);
        assertThat(grid.elementName(12)).isEqualTo("\"Line 1\".motor[1].grid[1,2]");
        // However it is written, a variable has one name.
        assertThat(TREE.find("Line 1.\"motor\"[ 1 ].\"grid\"[1, 2]").name()).isEqualTo("\"Line 1\".motor[1].grid[1,2]");
        assertThat(TREE.find("\"Start\"").name()).isEqualTo("Start");
        assertThat(grid.address(12).ids()).endsWith(18L);
    }

    @Test
    void eachNameOfTheListIsFound() {
        List<SymbolTree.Variable> l = new ArrayList<>();
        TREE.list(null, l::add);
        assertThat(l).hasSize(3 * (5 + 6) + 1);
        for (SymbolTree.Variable v : l) {
            assertThat(TREE.find(v.name()).name()).isEqualTo(v.name());
            for (int i = 0; i < v.count(); i++) {
                assertThat(TREE.find(v.elementName(i)).address(0)).isEqualTo(v.address(i));
            }
        }
        List<SymbolTree.Variable> none = new ArrayList<>();
        TREE.list("other", none::add);
        assertThat(none).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "Line 1", "Line 1.", "nothing", "Line 1.motor", "Line 1.motor.speed", "Line 1.motor[2]",
            "Line 1.motor[0].speed", "Line 1.motor[4].speed", "Line 1.motor[1,1].speed", "Line 1.motor[x].speed",
            "Line 1.motor[1", "Line 1.motor[1]speed", "Line 1.motor[1].speed.more", "Line 1.motor[1].nothing", "\"Line 1",
            "Line 1.motor[1].speed[0]", "Line 1.motor[1].grid[1]", "Line 1.motor[1].last[1].at"})
    void wrongNamesAreRefused(String name) {
        assertThatThrownBy(() -> TREE.find(name)).isInstanceOf(IllegalArgumentException.class).hasMessageMatching("(?s).{5,}");
    }

    @Test
    @Requirement({"REQ-PLUS-034", "REQ-PLUS-015"})
    void onlyADirectMemberOfABlockHasAChecksum() {
        TypeMember m = member("level", 9, S7Type.REAL, 0, 0);
        TypeMember known = new TypeMember(m.name(), m.id(), 0x8C95C2CEL, m.dataType(), m.flags(), 0, 0, 0, 0, List.of(), 0, 0);
        TypeMember array = member("list", 10, S7Type.REAL, 0, 0, 0, 2);
        TypeMember list = new TypeMember(array.name(), 10, 5, array.dataType(), array.flags(), 0, 0, 0, 0,
                array.dimensions(), 2, 0);
        SymbolTree t = new SymbolTree(List.of(new SymbolTree.Root("Tank", Ids.DATA_BLOCK + 1, 1),
                new SymbolTree.Root("", Ids.MARKERS, 2)), Map.of(1L, List.of(known, list, member("in", 11, null, 0, 2)),
                2L, List.of(known)));
        assertThat(t.find("Tank.level").address(0).check()).isEqualTo(0x888EC040L);
        assertThat(t.find("Tank.in.level").address(0).check()).isZero();
        assertThat(t.find("Tank.list").address(1).check()).isZero();
        assertThat(t.find("Tank.list[0]").address(0).check()).isZero();
        assertThat(t.find("level").address(0).check()).isZero();
    }

    private static List<String> names(String parent) {
        return TREE.children(parent).stream().map(SymbolTree.Child::name).toList();
    }

    @Test
    void oneLevelAtATime() {
        assertThat(names("")).containsExactly("\"Line 1\"", "Start");
        assertThat(TREE.children("").get(0).block()).isTrue();
        assertThat(TREE.children("").get(1).variable().type()).isEqualTo(S7Type.BOOL);
        assertThat(names("Line 1")).containsExactly("\"Line 1\".motor");
        assertThat(names("\"Line 1\".motor")).containsExactly("\"Line 1\".motor[1]", "\"Line 1\".motor[2]",
                "\"Line 1\".motor[3]");
        assertThat(TREE.children("Line 1.motor")).allMatch(SymbolTree.Child::element);
        assertThat(names("Line 1.motor[2]")).contains("\"Line 1\".motor[2].speed", "\"Line 1\".motor[2].last");
        assertThat(names("Line 1.motor[2].last")).containsExactly("\"Line 1\".motor[2].last.at");
        assertThat(names("Line 1.motor[2].cells")).hasSize(6).contains("\"Line 1\".motor[2].cells[2,3]");
        assertThat(TREE.children("Line 1.motor[2]").get(0).variable()).isEqualTo(TREE.find("Line 1.motor[2].speed"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"No", "Start", "Line 1.no", "Line 1.motor[9]", "Line 1.motor.last", "Line 1.motor[1].speed",
        "Line 1.motor[1].last[1]", "a..b"})
    void noEntriesBelow(String parent) {
        assertThatThrownBy(() -> TREE.children(parent)).isInstanceOf(SymbolTree.NameException.class);
    }

    @Test
    void sameNamesAreEqual() {
        List<SymbolTree.Root> roots = List.of(new SymbolTree.Root("A", 100, 2));
        SymbolTree one = new SymbolTree(roots, Map.of(2L, motor()));
        assertThat(one).isEqualTo(new SymbolTree(roots, Map.of(2L, motor())))
                .hasSameHashCodeAs(new SymbolTree(roots, Map.of(2L, motor())))
                .isNotEqualTo(new SymbolTree(roots, Map.of(2L, List.of()))).isNotEqualTo(TREE).isNotEqualTo("A");
    }

    @Test
    void partsOfAName() {
        assertThat(SymbolTree.parts("Line 1.\"motor\"[ 2 ].grid[1, 2]")).containsExactly("\"Line 1\"", "motor[2]",
                "grid[1,2]");
        assertThat(SymbolTree.normalized("Line 1.\"motor\"[ 2 ].speed")).isEqualTo("\"Line 1\".motor[2].speed");
    }

    @Test
    void quotes() {
        assertThat(SymbolTree.quoted("plain_1")).isEqualTo("plain_1");
        assertThat(SymbolTree.quoted("a.\"b\"")).isEqualTo("\"a.\"\"b\"\"\"");
        SymbolTree t = new SymbolTree(List.of(new SymbolTree.Root("a.\"b\"", 1, 3)), TREE.types());
        assertThat(t.find("\"a.\"\"b\"\"\".at").type()).isEqualTo(S7Type.DINT);
    }

    /** A CPU can describe types that hold each other. */
    @Test
    void typesThatHoldThemselvesEnd() {
        List<TypeMember> loop = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            loop.add(member("m" + i, 9L + i, null, 0, 1));
        }
        SymbolTree t = new SymbolTree(List.of(new SymbolTree.Root("x", 1, 1)), Map.of(1L, loop));
        assertThatThrownBy(() -> t.list(null, v -> {
        })).isInstanceOf(MalformedMessageException.class);
    }

    /** The forms of a member that this library reads and never writes. */
    @Test
    void otherFormsOfMembers() {
        String head = "0900000000000000";
        String offsets = "0400" + "0600" + "10000000" + "20000000";
        String types = "02000080"
                + head + "05" + "1000" + "00" + "2000" + "1000"
                + head + "13" + "2000" + "00" + offsets
                + head + "11" + "f000" + "00" + offsets + "07000000" + "00".repeat(24)
                + head + "11" + "0000" + "00" + offsets + "08000000" + "00".repeat(24) + "03000000" + "00".repeat(12)
                + "ffffffff" + "00000000".repeat(5) + "03000000" + "00000000".repeat(5);
        S7Data block = S7Data.ofHex(types);
        List<TypeMember> l = TypeMember.decodeTypes(new Reader(new Writer().u16(block.length()).octets(block).u16(0).data()));
        assertThat(l).hasSize(4);
        assertThat(l.get(0).optimized()).isEqualTo(0x10);
        assertThat(l.get(1).length()).isEqualTo(6);
        assertThat(l.get(2).type()).isEqualTo(7);
        assertThat(l.get(3).dimensions()).containsExactly(new TypeMember.Dimension(-1, 3));
    }
}
