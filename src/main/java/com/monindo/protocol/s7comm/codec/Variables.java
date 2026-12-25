package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.ReturnCode;
import com.monindo.protocol.s7comm.S7Data;
import java.util.ArrayList;
import java.util.List;

/** The jobs that read and write variables, and their answers. */
public final class Variables {

    /** The most items of one job. */
    public static final int MAX_ITEMS = 20;
    /** Octets of a read answer before its first data item. */
    public static final int READ_ANSWER = Pdu.ACK_HEADER + 2;
    /** Octets of a job before its first address item. */
    public static final int JOB = Pdu.JOB_HEADER + 2;

    private Variables() {
    }

    private static Writer head(int function, int count) {
        return new Writer().u8(function).u8(count);
    }

    /**
     * A read.
     *
     * @param items the items, 1 to 20
     * @return the job
     */
    public static Pdu read(List<Item> items) {
        Writer w = head(Pdu.READ, items.size());
        items.forEach(i -> i.encode(w));
        return Pdu.job(w.data(), S7Data.empty());
    }

    /**
     * A write.
     *
     * @param items the items, 1 to 20
     * @param data  the octets of each item
     * @return the job
     */
    public static Pdu write(List<Item> items, List<S7Data> data) {
        Writer w = head(Pdu.WRITE, items.size());
        items.forEach(i -> i.encode(w));
        List<DataItem> values = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            values.add(DataItem.request(items.get(i), data.get(i)));
        }
        return Pdu.job(w.data(), encode(values));
    }

    static S7Data encode(List<DataItem> values) {
        Writer w = new Writer();
        for (int i = 0; i < values.size(); i++) {
            values.get(i).encode(w, i == values.size() - 1);
        }
        return w.data();
    }

    /**
     * The items of a job.
     *
     * @param job a read or a write
     * @return the items
     * @throws MalformedMessageException if the count is 0 or over 20, or the items do not fit
     */
    public static List<Item> items(Pdu job) {
        Reader r = new Reader(job.parameters());
        r.skip(1);
        return items(r, r.u8());
    }

    /** The items until the end of the source. */
    static List<Item> items(Reader r, int count) {
        if (count < 1 || count > MAX_ITEMS) {
            throw new MalformedMessageException("a job has 1 to 20 items");
        }
        List<Item> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            items.add(Item.decode(r));
            if (fills(items.get(i)) && i < count - 1 && r.remaining() % 2 != 0) {
                r.skip(1); // An item of an odd length has a fill octet.
            }
        }
        if (r.remaining() > 0) {
            throw new MalformedMessageException("octets after the last item");
        }
        return items;
    }

    private static boolean fills(Item i) {
        return i.size() == 0 || i.octets() % 2 != 0;
    }

    /**
     * The data items of a write job.
     *
     * @param job   the job
     * @param count the number of address items
     * @return the data items
     * @throws MalformedMessageException if they do not fit
     */
    public static List<DataItem> values(Pdu job, int count) {
        return decode(job.data(), count, false);
    }

    private static List<DataItem> decode(S7Data data, int count, boolean answer) {
        Reader r = new Reader(data);
        List<DataItem> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(DataItem.decode(r, answer));
        }
        if (r.remaining() > 0) {
            throw new MalformedMessageException("octets after the last data item");
        }
        return out;
    }

    /**
     * The answer to a read.
     *
     * @param job    the job
     * @param values one data item for each address item
     * @return the answer
     */
    public static Pdu readAnswer(Pdu job, List<DataItem> values) {
        return job.answer(0, head(Pdu.READ, values.size()).data(), encode(values));
    }

    /**
     * The answer to a write.
     *
     * @param job   the job
     * @param codes one code for each address item
     * @return the answer
     */
    public static Pdu writeAnswer(Pdu job, List<ReturnCode> codes) {
        Writer w = new Writer();
        codes.forEach(c -> w.u8(c.code()));
        return job.answer(0, head(Pdu.WRITE, codes.size()).data(), w.data());
    }

    private static void answered(Pdu answer, int function, int count) {
        Reader r = new Reader(answer.parameters());
        if (r.u8() != function || r.u8() != count) {
            throw new MalformedMessageException("the answer does not go with the request");
        }
    }

    /**
     * Checks and decodes the answer to a read.
     *
     * @param answer the answer
     * @param items  the items of the job
     * @return one data item for each address item
     * @throws MalformedMessageException if the answer does not go with the job
     */
    public static List<DataItem> readResult(Pdu answer, List<Item> items) {
        answered(answer, Pdu.READ, items.size());
        List<DataItem> values = decode(answer.data(), items.size(), true);
        for (int i = 0; i < values.size(); i++) {
            // The octets of a short form depend on its return codes: Range.decode checks them.
            if (values.get(i).code().success() && items.get(i).ranges().isEmpty()
                    && values.get(i).data().length() != items.get(i).valueOctets()) {
                throw new MalformedMessageException("the answer has another length than the request");
            }
        }
        return values;
    }

    /**
     * Checks and decodes the answer to a write.
     *
     * @param answer the answer
     * @param count  the number of items of the job
     * @return one code for each item
     * @throws MalformedMessageException if the answer does not go with the job
     */
    public static List<ReturnCode> writeResult(Pdu answer, int count) {
        answered(answer, Pdu.WRITE, count);
        if (answer.data().length() != count) {
            throw new MalformedMessageException("the answer has another number of results than the request");
        }
        List<ReturnCode> codes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            codes.add(new ReturnCode((int) answer.data().unsigned(i, 1)));
        }
        return codes;
    }
}
