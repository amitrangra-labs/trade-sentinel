package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.Bracket;
import com.amitrangralabs.tradesentinel.domain.object.EquityPoint;
import com.amitrangralabs.tradesentinel.domain.object.Instrument;
import com.amitrangralabs.tradesentinel.domain.object.Money;
import com.amitrangralabs.tradesentinel.domain.object.OpenLot;
import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.domain.object.PendingEntry;
import com.amitrangralabs.tradesentinel.domain.object.Portfolio;
import com.amitrangralabs.tradesentinel.domain.object.Position;
import com.amitrangralabs.tradesentinel.domain.object.Trade;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts a {@link PaperState} to and from a single JSON document, using the Jackson tree model so
 * the only JSON dependency is {@code jackson-databind}. Amounts are written as full-precision decimal
 * strings (single currency, EUR) and dates as ISO-8601. Shared by every {@code PaperStateStore}
 * implementation (file, database, …) so the persisted format is identical wherever state lives.
 */
public final class PaperStateJson {

    private final ObjectMapper mapper = new ObjectMapper();

    public String serialize(PaperState state) {
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(toJson(state));
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException("failed serializing paper state", e);
        }
    }

    public PaperState deserialize(String json) {
        try {
            return fromJson(mapper.readTree(json));
        } catch (IOException e) {
            throw new UncheckedIOException("failed deserializing paper state", e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Write
    // ---------------------------------------------------------------------------------------------

    private ObjectNode toJson(PaperState s) {
        ObjectNode root = mapper.createObjectNode();
        root.put("initialCapital", plain(s.initialCapital()));
        if (s.lastProcessedDate() != null) {
            root.put("lastProcessedDate", s.lastProcessedDate().toString());
        } else {
            root.putNull("lastProcessedDate");
        }
        root.put("startOfDayEquity", plain(s.startOfDayEquity()));

        Portfolio p = s.portfolio();
        ObjectNode portfolio = root.putObject("portfolio");
        portfolio.put("cash", plain(p.cash()));
        portfolio.put("realized", plain(p.realized()));
        ArrayNode positions = portfolio.putArray("positions");
        p.positions().forEach((instrument, pos) -> {
            ObjectNode n = positions.addObject();
            n.put("symbol", instrument.symbol());
            n.put("quantity", pos.quantity());
            n.put("avgPrice", pos.avgPrice().toPlainString());
        });

        ArrayNode brackets = root.putArray("brackets");
        s.brackets().forEach((instrument, b) -> writeBracket(brackets.addObject(), instrument, b));

        ArrayNode cooldowns = root.putArray("cooldownUntil");
        s.cooldownUntil().forEach((instrument, date) -> {
            ObjectNode n = cooldowns.addObject();
            n.put("symbol", instrument.symbol());
            n.put("date", date.toString());
        });

        ArrayNode pending = root.putArray("pending");
        s.pending().forEach((instrument, pe) -> {
            ObjectNode n = pending.addObject();
            n.put("symbol", instrument.symbol());
            n.put("quantity", pe.quantity());
            writeBracketFields(n.putObject("bracket"), pe.bracket());
        });

        ArrayNode open = root.putArray("open");
        s.open().forEach((instrument, lot) -> {
            ObjectNode n = open.addObject();
            n.put("symbol", instrument.symbol());
            n.put("entryDate", lot.entryDate().toString());
            n.put("entryPrice", lot.entryPrice().toPlainString());
            n.put("quantity", lot.quantity());
            n.put("entryFee", plain(lot.entryFee()));
        });

        ArrayNode trades = root.putArray("trades");
        for (Trade t : s.trades()) {
            ObjectNode n = trades.addObject();
            n.put("symbol", t.instrument().symbol());
            n.put("entryDate", t.entryDate().toString());
            n.put("entryPrice", t.entryPrice().toPlainString());
            n.put("exitDate", t.exitDate().toString());
            n.put("exitPrice", t.exitPrice().toPlainString());
            n.put("quantity", t.quantity());
            n.put("netPnl", plain(t.netPnl()));
            n.put("exitReason", t.exitReason());
        }

        ArrayNode curve = root.putArray("equityCurve");
        for (EquityPoint point : s.equityCurve()) {
            ObjectNode n = curve.addObject();
            n.put("date", point.date().toString());
            n.put("equity", plain(point.equity()));
            n.put("realizedToday", plain(point.realizedToday()));
        }
        return root;
    }

    private void writeBracket(ObjectNode node, Instrument instrument, Bracket b) {
        node.put("symbol", instrument.symbol());
        node.put("entry", b.entry().toPlainString());
        node.put("stop", b.stop().toPlainString());
        node.put("target", b.target().toPlainString());
    }

    private void writeBracketFields(ObjectNode node, Bracket b) {
        node.put("entry", b.entry().toPlainString());
        node.put("stop", b.stop().toPlainString());
        node.put("target", b.target().toPlainString());
    }

    // ---------------------------------------------------------------------------------------------
    // Read
    // ---------------------------------------------------------------------------------------------

    private PaperState fromJson(JsonNode root) {
        Money initial = money(root.get("initialCapital"));
        JsonNode lpd = root.get("lastProcessedDate");
        LocalDate lastProcessed = (lpd == null || lpd.isNull()) ? null : LocalDate.parse(lpd.asText());
        Money startOfDay = money(root.get("startOfDayEquity"));

        JsonNode p = root.get("portfolio");
        Map<Instrument, Position> positions = new LinkedHashMap<>();
        for (JsonNode n : p.withArray("positions")) {
            Instrument instrument = Instrument.of(n.get("symbol").asText());
            positions.put(instrument, new Position(instrument, n.get("quantity").asInt(), bd(n.get("avgPrice"))));
        }
        Portfolio portfolio = Portfolio.of(money(p.get("cash")), positions, money(p.get("realized")));

        Map<Instrument, Bracket> brackets = new LinkedHashMap<>();
        for (JsonNode n : root.withArray("brackets")) {
            brackets.put(Instrument.of(n.get("symbol").asText()), bracket(n));
        }

        Map<Instrument, LocalDate> cooldownUntil = new LinkedHashMap<>();
        for (JsonNode n : root.withArray("cooldownUntil")) {
            cooldownUntil.put(Instrument.of(n.get("symbol").asText()), LocalDate.parse(n.get("date").asText()));
        }

        Map<Instrument, PendingEntry> pending = new LinkedHashMap<>();
        for (JsonNode n : root.withArray("pending")) {
            pending.put(Instrument.of(n.get("symbol").asText()),
                    new PendingEntry(n.get("quantity").asInt(), bracket(n.get("bracket"))));
        }

        Map<Instrument, OpenLot> open = new LinkedHashMap<>();
        for (JsonNode n : root.withArray("open")) {
            open.put(Instrument.of(n.get("symbol").asText()),
                    new OpenLot(LocalDate.parse(n.get("entryDate").asText()), bd(n.get("entryPrice")),
                            n.get("quantity").asInt(), money(n.get("entryFee"))));
        }

        List<Trade> trades = new ArrayList<>();
        for (JsonNode n : root.withArray("trades")) {
            Instrument instrument = Instrument.of(n.get("symbol").asText());
            trades.add(new Trade(instrument,
                    LocalDate.parse(n.get("entryDate").asText()), bd(n.get("entryPrice")),
                    LocalDate.parse(n.get("exitDate").asText()), bd(n.get("exitPrice")),
                    n.get("quantity").asInt(), money(n.get("netPnl")), n.get("exitReason").asText()));
        }

        List<EquityPoint> curve = new ArrayList<>();
        for (JsonNode n : root.withArray("equityCurve")) {
            curve.add(new EquityPoint(LocalDate.parse(n.get("date").asText()),
                    money(n.get("equity")), money(n.get("realizedToday"))));
        }

        return new PaperState(initial, lastProcessed, portfolio, startOfDay,
                brackets, cooldownUntil, pending, open, trades, curve);
    }

    private static Bracket bracket(JsonNode n) {
        return new Bracket(bd(n.get("entry")), bd(n.get("stop")), bd(n.get("target")));
    }

    private static String plain(Money money) {
        return money.amount().toPlainString();
    }

    private static Money money(JsonNode node) {
        return Money.ofEur(new BigDecimal(node.asText()));
    }

    private static BigDecimal bd(JsonNode node) {
        return new BigDecimal(node.asText());
    }
}
