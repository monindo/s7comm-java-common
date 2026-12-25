package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.S7PlusErrorException;
import com.monindo.protocol.s7comm.codec.Reader;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The bodies of the requests and of their answers. */
public final class PlusRequests {

    /** The octets of a body that follow the integrity id, for most requests. */
    public static final int FILL = 4;
    private static final int EXPLORE_FILL = 5;
    private static final int SHORT_FILL = 3;
    private static final long QUALIFIER = 1256;
    private static final long OLD_PLCSIM = 8_405_312;
    private static final int MOST_ITEMS = 1_000;
    private static final long REFERENCE_LIST = 0x8000_0000L;
    private static final long REFERENCE_ITEM = 0x8004_0000L;

    /**
     * The body of a request, and where its integrity id goes.
     *
     * @param function the function
     * @param head     the octets before the integrity id
     * @param tail     the octets after it
     */
    public record Body(int function, S7Data head, S7Data tail) {

        /**
         * The body.
         *
         * @param integrity the integrity id, or -1 for none
         * @return the octets
         */
        public S7Data with(long integrity) {
            Writer w = new Writer().octets(head);
            if (integrity >= 0) {
                Vlq.u32(w, integrity);
            }
            return w.octets(tail).data();
        }

        /** {@return this request with the old form of its qualifier, for a session without integrity ids} */
        public Body old() {
            boolean qualified = function == Ids.GET_MULTI || function == Ids.SET_MULTI
                    || function == Ids.DELETE_OBJECT && head.length() > 0;
            return qualified ? new Body(function, new Writer().octets(head).zeros(2).data(), tail) : this;
        }
    }

    /**
     * What the answer to a read or a write holds.
     *
     * @param result the return value
     * @param values the values by item number, from 1
     * @param octets the values as the CPU sent them, by item number: flags, type and content
     * @param errors the errors by item number, from 1
     */
    public record Items(ReturnValue result, Map<Integer, PlusValue> values, Map<Integer, S7Data> octets,
            Map<Integer, ReturnValue> errors) {

        /** Copies the collections. */
        public Items {
            values = Map.copyOf(values);
            octets = Map.copyOf(octets);
            errors = Map.copyOf(errors);
        }
    }

    /**
     * What a server reads from a read or a write.
     *
     * @param object    the first field: 0, or the object whose attributes are meant
     * @param addresses the addresses
     * @param values    the values by item number, from 1; empty for a read
     */
    public record Asked(long object, List<ItemAddress> addresses, Map<Integer, PlusValue> values) {

        /** Copies the collections. */
        public Asked {
            addresses = List.copyOf(addresses);
            values = Map.copyOf(values);
        }
    }

    /**
     * What a server reads from the creation of an object.
     *
     * @param parent the object that gets the new one
     * @param object the new object
     */
    public record Creation(long parent, PlusObject object) {
    }

    /**
     * The answer to the creation of an object.
     *
     * @param result  the return value
     * @param ids     the numbers of the new objects
     * @param objects the objects that the CPU describes
     */
    public record Created(ReturnValue result, List<Long> ids, List<PlusObject> objects) {

        /** Copies the collections. */
        public Created {
            ids = List.copyOf(ids);
            objects = List.copyOf(objects);
        }
    }

    /**
     * An item of a subscription.
     *
     * @param reference the number that the notifications give
     * @param address   the address
     */
    public record Reference(long reference, ItemAddress address) {
    }

    private PlusRequests() {
    }

    private static S7Data fill(int octets) {
        return new Writer().zeros(octets).data();
    }

    private static void qualifier(Writer w) {
        qualifierStart(w);
        w.u8(0).u8(0);
    }

    /** The qualifier up to its key, which has two forms. */
    private static void qualifierStart(Writer w) {
        w.u32(QUALIFIER);
        Vlq.u32(w, 1257);
        PlusValue.number(PlusValue.RID, 0).encode(w);
        Vlq.u32(w, 1258);
        PlusValue.number(PlusValue.AID, 0).encode(w);
        Vlq.u32(w, 1259);
        w.u8(0).u8(PlusValue.UDINT);
    }

    /** {@return the first request} */
    public static Body initSsl() {
        return new Body(Ids.INIT_SSL, S7Data.empty(), fill(FILL));
    }

    /**
     * The creation of a session.
     *
     * @param name the name of the client
     * @return the request
     */
    public static Body createSession(String name) {
        Map<Long, PlusValue> a = new LinkedHashMap<>();
        a.put(Ids.NAME, PlusValue.text(name));
        a.put(289L, PlusValue.text("1:::6.0::" + name));
        a.put(296L, PlusValue.text(name));
        a.put(297L, PlusValue.text(""));
        a.put(298L, PlusValue.text(name));
        a.put(299L, PlusValue.number(PlusValue.UDINT, 1));
        a.put(300L, PlusValue.number(PlusValue.RID, 0x80C3_C901L));
        a.put(301L, PlusValue.text(""));
        PlusObject container = PlusObject.of(Ids.NEW_OBJECT, Ids.CLASS_SUBSCRIPTIONS,
                Map.of(Ids.NAME, PlusValue.text("SubscriptionContainer")));
        return create(Ids.SESSIONS, PlusObject.of(Ids.NEW_OBJECT, Ids.CLASS_SESSION, a, container));
    }

    private static Body create(long parent, PlusObject object) {
        Writer head = new Writer().u32(parent);
        PlusValue.number(PlusValue.UDINT, 0).encode(head);
        Writer tail = new Writer();
        object.encode(tail);
        return new Body(Ids.CREATE_OBJECT, head.zeros(FILL).data(), tail.zeros(FILL).data());
    }

    /**
     * The creation of a subscription.
     *
     * @param container the container of the session
     * @param items     the items
     * @param cycle     the cycle in milliseconds
     * @param credit    the credit, or -1 for no limit
     * @param counter   the change counter, 1 to 255
     * @return the request
     */
    public static Body subscribe(long container, List<Reference> items, long cycle, int credit, int counter) {
        List<Long> list = new ArrayList<>(List.of(REFERENCE_LIST | (long) counter << 16, 0L, (long) items.size()));
        for (Reference i : items) {
            ItemAddress a = i.address();
            list.addAll(List.of(REFERENCE_ITEM | a.ids().size() + 1, i.reference(), 0L, a.area(), a.check(), a.subArea()));
            list.addAll(a.ids());
        }
        long relation = 0x7FFF_C000L + counter;
        Map<Long, PlusValue> a = new LinkedHashMap<>();
        a.put(Ids.NAME, PlusValue.text("Subscription_" + relation));
        a.put(1082L, PlusValue.number(PlusValue.USINT, 0));
        a.put(1002L, PlusValue.number(PlusValue.UINT, 0));
        a.put(1003L, PlusValue.number(PlusValue.LINT, 0));
        a.put(1040L, PlusValue.number(PlusValue.USINT, 0x14));
        a.put(1041L, PlusValue.number(PlusValue.BOOL, 1));
        a.put(Ids.SUBSCRIPTION_ITEMS, PlusValue.array(PlusValue.LIST, PlusValue.UDINT, list));
        a.put(Ids.SUBSCRIPTION_CYCLE, PlusValue.number(PlusValue.UDINT, cycle));
        a.put(1051L, PlusValue.number(PlusValue.USINT, 0));
        a.put(1052L, PlusValue.number(PlusValue.USINT, 0));
        a.put(Ids.CREDIT, PlusValue.number(PlusValue.INT, credit));
        a.put(1054L, PlusValue.number(PlusValue.UINT, 0xFFFF));
        a.put(1055L, PlusValue.number(PlusValue.USINT, 0));
        return create(container, PlusObject.of(relation, Ids.CLASS_SUBSCRIPTION, a));
    }

    /**
     * Reads the items of a subscription.
     *
     * @param list the value of the list
     * @return the items
     * @throws MalformedMessageException if the list does not decode
     */
    public static List<Reference> references(PlusValue list) {
        List<Long> l = list.asNumbers();
        List<Reference> items = new ArrayList<>();
        try {
            long count = l.get(2);
            int at = 3;
            for (long i = 0; i < count; i++) {
                int ids = (int) (l.get(at) & 0xFFFF) - 1;
                items.add(new Reference(l.get(at + 1), new ItemAddress(l.get(at + 4), l.get(at + 3), l.get(at + 5),
                        l.subList(at + 6, at + 6 + ids))));
                at += 6 + ids;
            }
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            throw new MalformedMessageException("list of items cut short");
        }
        return items;
    }

    /**
     * The end of the session or of an object in it.
     *
     * @param object the object, or 0 for the session
     * @return the request
     */
    public static Body delete(long object) {
        if (object == 0) {
            return new Body(Ids.DELETE_OBJECT, S7Data.empty(), fill(FILL));
        }
        Writer w = new Writer().u32(object).u8(0);
        qualifier(w);
        return new Body(Ids.DELETE_OBJECT, w.data(), fill(FILL));
    }

    private static void addresses(Writer w, List<ItemAddress> items) {
        w.u32(0);
        Vlq.u32(w, items.size());
        Vlq.u32(w, items.stream().mapToInt(ItemAddress::fields).sum());
        items.forEach(i -> i.encode(w));
    }

    /**
     * A read.
     *
     * @param items the addresses
     * @return the request
     */
    public static Body read(List<ItemAddress> items) {
        Writer w = new Writer();
        addresses(w, items);
        qualifier(w);
        return new Body(Ids.GET_MULTI, w.data(), fill(FILL));
    }

    private static void values(Writer w, List<PlusValue> values) {
        for (int i = 0; i < values.size(); i++) {
            Vlq.u32(w, i + 1L);
            values.get(i).encode(w);
        }
        w.u8(0);
        qualifier(w);
    }

    /**
     * A write.
     *
     * @param items  the addresses
     * @param values the values, one for each address
     * @return the request
     */
    public static Body write(List<ItemAddress> items, List<PlusValue> values) {
        Writer w = new Writer();
        addresses(w, items);
        values(w, values);
        return new Body(Ids.SET_MULTI, w.data(), fill(FILL));
    }

    private static PlusValue returned(PlusValue version, boolean simulator) {
        if (version.type() != PlusValue.STRUCT) {
            return version;
        }
        Map<Long, PlusValue> members = new LinkedHashMap<>(version.asStruct().members());
        members.computeIfPresent(Ids.DEVICE_TEXT, (id, v) -> PlusValue.text(""));
        if (simulator) { // The values of a real CPU: the simulator refuses the password after its own.
            members.computeIfPresent(Ids.SYSTEM_VERSION, (id, v) -> PlusValue.number(PlusValue.UDINT, 512));
            members.computeIfPresent(Ids.PROJECT_VERSION, (id, v) -> PlusValue.number(PlusValue.UDINT, 512));
            members.computeIfPresent(317L, (id, v) -> PlusValue.number(PlusValue.UDINT, OLD_PLCSIM));
            members.computeIfPresent(318L, (id, v) -> PlusValue.number(PlusValue.UDINT, OLD_PLCSIM));
        }
        return PlusValue.struct(version.asStruct().id(), members);
    }

    /**
     * The setup of a session.
     *
     * @param session its number
     * @param version the version structure that the CPU sent
     * @return the request
     */
    public static Body setup(long session, PlusValue version) {
        Writer w = new Writer().u32(session).u8(1).u8(1);
        Vlq.u32(w, Ids.SESSION_VERSION);
        values(w, List.of(returned(version, false)));
        return new Body(Ids.SET_MULTI, w.data(), fill(FILL));
    }

    /**
     * The setup of a session with a session key.
     *
     * @param session  its number
     * @param version  the version structure that the CPU sent
     * @param security the structure of {@link SessionKeys#structure}
     * @param family   the family of the public key
     * @return the request
     */
    public static Body setup(long session, PlusValue version, PlusValue security, int family) {
        Writer w = new Writer().u32(session).u8(2).u8(2);
        Vlq.u32(w, Ids.SECURITY);
        Vlq.u32(w, Ids.SESSION_VERSION);
        values(w, List.of(security, returned(version, family == CpuKey.SIMULATOR)));
        return new Body(Ids.SET_MULTI, w.data(), fill(FILL));
    }

    /**
     * The activation of a session with a session key.
     *
     * @param session  its number
     * @param sequence the sequence number of this request
     * @return the request
     */
    public static Body activate(long session, int sequence) {
        Writer w = new Writer().u32(session).u8(1);
        Vlq.u32(w, Ids.ACTIVATION);
        PlusValue.number(PlusValue.USINT, 5).encode(w);
        qualifierStart(w);
        return new Body(Ids.SET_VARIABLE, w.u32(sequence).data(), fill(SHORT_FILL));
    }

    /**
     * The read of the challenge for a password, in the form of an S7-1200 without TLS.
     *
     * @param session  its number
     * @param sequence the sequence number of this request
     * @return the request
     */
    public static Body oldChallenge(long session, int sequence) {
        Writer w = new Writer().u32(session).u8(PlusValue.LIST).u8(PlusValue.UDINT).u8(1);
        Vlq.u32(w, Ids.CHALLENGE);
        qualifierStart(w);
        return new Body(Ids.GET_ATTRIBUTE, w.u32(sequence).u8(1).data(), fill(SHORT_FILL));
    }

    /**
     * The write of a sealed password.
     *
     * @param session its number
     * @param box     the sealed password
     * @return the request
     */
    public static Body sealedPassword(long session, S7Data box) {
        Writer w = new Writer().u32(session).u8(PlusValue.LIST).u8(PlusValue.UDINT).u8(1);
        Vlq.u32(w, Ids.NEW_ANSWER);
        qualifierStart(w);
        PlusValue.blob(box).encode(w.u32(1));
        return new Body(Ids.SET_ATTRIBUTE, w.data(), fill(FILL));
    }

    /**
     * The read of one attribute.
     *
     * @param object    the object
     * @param attribute the attribute
     * @return the request
     */
    public static Body attribute(long object, long attribute) {
        Writer w = new Writer().u32(object).u8(PlusValue.LIST).u8(PlusValue.UDINT).u8(1);
        Vlq.u32(w, attribute);
        qualifier(w);
        return new Body(Ids.GET_ATTRIBUTE, w.u16(1).data(), fill(FILL));
    }

    /**
     * The write of one attribute.
     *
     * @param object    the object
     * @param attribute the attribute
     * @param value     the value
     * @return the request
     */
    public static Body setAttribute(long object, long attribute, PlusValue value) {
        Writer w = new Writer().u32(object).u8(1);
        Vlq.u32(w, attribute);
        value.encode(w);
        qualifier(w);
        return new Body(Ids.SET_VARIABLE, w.u8(0).data(), fill(FILL));
    }

    /**
     * A look at an object.
     *
     * @param object     the object
     * @param attributes the attributes to tell, or none for all
     * @return the request
     */
    public static Body explore(long object, List<Long> attributes) {
        Writer w = new Writer().u32(object).u8(0).u8(1).u8(1).u8(0).u8(0);
        Vlq.u32(w, attributes.size());
        attributes.forEach(a -> Vlq.u32(w, a));
        return new Body(Ids.EXPLORE, w.data(), fill(EXPLORE_FILL));
    }

    /**
     * Reads the answer to a read or a write.
     *
     * @param body       the body
     * @param withValues {@code true} for a read
     * @return the items
     * @throws MalformedMessageException if it does not decode
     */
    public static Items items(S7Data body, boolean withValues) {
        Reader r = new Reader(body);
        ReturnValue result = new ReturnValue(Vlq.u64(r));
        Map<Integer, PlusValue> values = new TreeMap<>();
        Map<Integer, S7Data> octets = new TreeMap<>();
        Map<Integer, ReturnValue> errors = new TreeMap<>();
        if (!result.failed()) {
            int item;
            while (withValues && (item = item(r)) != 0) {
                int from = r.position();
                values.put(item, PlusValue.decode(r));
                octets.put(item, r.since(from));
            }
            while ((item = item(r)) != 0) {
                errors.put(item, new ReturnValue(Vlq.u64(r)));
            }
        }
        return new Items(result, values, octets, errors);
    }

    private static int item(Reader r) {
        long n = Vlq.u32(r);
        if (n > MOST_ITEMS) {
            throw new MalformedMessageException("item number out of range");
        }
        return (int) n;
    }

    /**
     * Writes the answer to a read or a write, without its integrity id.
     *
     * @param values the values by item number, or {@code null} for a write
     * @param errors the errors by item number
     * @return the octets
     */
    public static S7Data itemsAnswer(Map<Integer, PlusValue> values, Map<Integer, ReturnValue> errors) {
        Writer w = new Writer();
        Vlq.u64(w, errors.isEmpty() ? 0 : ReturnValue.SOME_FAILED);
        if (values != null) {
            values.forEach((item, value) -> {
                Vlq.u32(w, item);
                value.encode(w);
            });
            w.u8(0);
        }
        errors.forEach((item, error) -> {
            Vlq.u32(w, item);
            Vlq.u64(w, error.bits());
        });
        return w.u8(0).data();
    }

    /**
     * Reads a read or a write, for a server.
     *
     * @param body       the body
     * @param withValues {@code true} for a write
     * @return what it asks
     * @throws MalformedMessageException if it does not decode
     */
    public static Asked asked(S7Data body, boolean withValues) {
        Reader r = new Reader(body);
        long object = r.u32();
        long count = Vlq.u32(r);
        long fields = Vlq.u32(r);
        if (count > MOST_ITEMS || fields > r.remaining()) {
            throw new MalformedMessageException("too many items");
        }
        List<ItemAddress> l = new ArrayList<>();
        for (long i = 0; i < count; i++) {
            l.add(object == 0 ? ItemAddress.decode(r) : new ItemAddress(object, 0, List.of(Vlq.u32(r))));
        }
        Map<Integer, PlusValue> values = new TreeMap<>();
        int item;
        while (withValues && (item = item(r)) != 0) {
            values.put(item, PlusValue.decode(r));
        }
        return new Asked(object, l, values);
    }

    /**
     * Reads the creation of an object, for a server.
     *
     * @param body the body
     * @param numbered {@code true} if an integrity id comes before the object
     * @return the request
     * @throws MalformedMessageException if it does not decode
     */
    public static Creation creation(S7Data body, boolean numbered) {
        Reader r = new Reader(body);
        long parent = r.u32();
        PlusValue.decode(r);
        r.skip(FILL);
        if (numbered) {
            Vlq.u32(r);
        }
        List<PlusObject> l = PlusObject.decodeAll(r);
        if (l.size() != 1) {
            throw new MalformedMessageException("one object was expected");
        }
        return new Creation(parent, l.get(0));
    }

    /**
     * One attribute of a request.
     *
     * @param object    the object
     * @param attribute the attribute
     * @param value     the new value, or {@code null} in a read
     */
    public record Single(long object, long attribute, PlusValue value) {
    }

    /**
     * Reads a request for one attribute.
     *
     * @param body  the body
     * @param write {@code true} for a write
     * @return the request
     * @throws MalformedMessageException if it does not decode, or names more than one attribute
     */
    public static Single single(S7Data body, boolean write) {
        return single(new Reader(body), write);
    }

    private static Single single(Reader r, boolean write) {
        long object = r.u32();
        r.skip(write ? 0 : 2); // The shape and the type of the list of attributes.
        if (Vlq.u32(r) != 1) {
            throw new MalformedMessageException("one attribute was expected");
        }
        return new Single(object, Vlq.u32(r), write ? PlusValue.decode(r) : null);
    }

    /**
     * Reads the write of a sealed password, for a server.
     *
     * @param body the body
     * @return the request
     * @throws MalformedMessageException if it does not decode
     */
    public static Single sealed(S7Data body) {
        Reader r = new Reader(body);
        Single q = single(r, false);
        if (r.u32() != QUALIFIER) {
            throw new MalformedMessageException("a qualifier was expected");
        }
        for (int i = 0; i < 2; i++) {
            Vlq.u32(r);
            PlusValue.decode(r);
        }
        Vlq.u32(r);
        r.skip(2);
        r.skip(r.u8() == 0 ? 3 : 1); // The old key has 4 octets; the new one is short, with a zero after it.
        return new Single(q.object(), q.attribute(), PlusValue.decode(r));
    }

    /**
     * Reads the integrity id of a request, for a server.
     *
     * @param q the request
     * @return the id that the answer has; the id of the client and its sequence number make it
     */
    public static long integrity(PlusMessage q) {
        S7Data b = q.body();
        int end = b.length() - (q.function() == Ids.EXPLORE ? EXPLORE_FILL : FILL);
        if (q.function() == Ids.CREATE_OBJECT) {
            Reader r = new Reader(b);
            r.skip(4);
            PlusValue.decode(r);
            r.skip(FILL);
            return Vlq.u32(r) + q.sequence() & 0xFFFF_FFFFL;
        }
        if (end <= 0 || (b.unsigned(end - 1, 1) & 0x80) != 0) {
            return q.sequence();
        }
        int start = end - 1;
        while (start > 0 && end - start < 5 && (b.unsigned(start - 1, 1) & 0x80) != 0) {
            start--;
        }
        while (start < end - 1 && b.unsigned(start, 1) == 0x80) {
            start++;
        }
        long id = 0;
        for (int i = start; i < end; i++) {
            id = id << 7 | b.unsigned(i, 1) & 0x7F;
        }
        return id + q.sequence() & 0xFFFF_FFFFL;
    }

    /**
     * Writes an answer with one value.
     *
     * @param value the value
     * @param keyed {@code true} in a session with a session key, whose answers have no octet before the value
     * @return the body
     */
    public static S7Data singleAnswer(PlusValue value, boolean keyed) {
        Writer w = new Writer().zeros(keyed ? 1 : 2);
        value.encode(w);
        return w.data();
    }

    /**
     * Writes the answer to the creation of an object.
     *
     * @param ids    the numbers of the new objects
     * @param object the description of a session, or {@code null}
     * @return the body
     */
    public static S7Data createdAnswer(List<Long> ids, PlusObject object) {
        Writer w = new Writer().u8(0).u8(ids.size());
        ids.forEach(id -> Vlq.u32(w, id));
        if (object != null) {
            object.encode(w);
        }
        return w.data();
    }

    /**
     * Writes an answer that is only a result.
     *
     * @param result the result
     * @return the body
     */
    public static S7Data resultAnswer(long result) {
        Writer w = new Writer();
        Vlq.u64(w, result);
        return w.data();
    }

    /**
     * Writes the answer to a request for objects, with its integrity id.
     *
     * @param object    the object that was asked
     * @param integrity the integrity id
     * @param objects   the objects
     * @return the body
     */
    public static S7Data exploredAnswer(long object, long integrity, List<PlusObject> objects) {
        Writer w = new Writer().u8(0).u32(object);
        Vlq.u32(w, integrity);
        objects.forEach(o -> o.encode(w));
        return w.zeros(FILL).data();
    }

    /**
     * Reads the answer to the creation of an object.
     *
     * @param body       the body
     * @param withObject {@code true} for a session: its description follows
     * @return the answer
     * @throws MalformedMessageException if it does not decode
     */
    public static Created created(S7Data body, boolean withObject) {
        Reader r = new Reader(body);
        ReturnValue result = new ReturnValue(Vlq.u64(r));
        List<Long> ids = new ArrayList<>();
        if (r.remaining() > 0) {
            int count = r.u8();
            for (int i = 0; i < count; i++) {
                ids.add(Vlq.u32(r));
            }
        }
        return new Created(result, ids, withObject ? PlusObject.decodeAll(r) : List.of());
    }

    /**
     * Reads the answer to the read of an attribute.
     *
     * @param body the body
     * @param what what was asked, for the failure
     * @return the value
     * @throws S7PlusErrorException if the CPU refuses
     * @throws MalformedMessageException if it does not decode
     */
    public static PlusValue attributeAnswer(S7Data body, String what) {
        Reader r = new Reader(body);
        new ReturnValue(Vlq.u64(r)).check(what);
        S7Data rest = r.rest();
        if (rest.length() < 3) {
            throw new MalformedMessageException("answer without a value");
        }
        Reader value = new Reader(rest);
        // Over TLS a zero comes before the value. Without TLS it does not. A value starts with its flags and its type.
        int second = (int) rest.unsigned(1, 1);
        boolean array = second == PlusValue.ARRAY && rest.unsigned(2, 1) == PlusValue.USINT;
        value.skip(rest.unsigned(0, 1) == 0 && (second == 0 || second == PlusValue.LIST || array) ? 1 : 0);
        return PlusValue.decode(value);
    }

    /**
     * Reads the answer to a look at an object.
     *
     * @param body the body
     * @param what what was asked, for the failure
     * @return the objects
     * @throws S7PlusErrorException if the CPU refuses
     * @throws MalformedMessageException if it does not decode
     */
    public static List<PlusObject> explored(S7Data body, String what) {
        Reader r = new Reader(body);
        new ReturnValue(Vlq.u64(r)).check(what);
        S7Data rest = r.rest();
        Reader objects = new Reader(rest);
        if (rest.length() > 0 && rest.unsigned(0, 1) != PlusObject.START) {
            objects.skip(4); // The object that was asked. The integrity id follows.
            Vlq.u32(objects);
        }
        return PlusObject.decodeAll(objects);
    }
}
