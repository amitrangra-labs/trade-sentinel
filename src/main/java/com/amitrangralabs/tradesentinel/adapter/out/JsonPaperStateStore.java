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
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * File-backed {@link PaperStateStore} using a single JSON document. Amounts are written as
 * full-precision decimal strings (single currency, EUR) and dates as ISO-8601, using the tree model
 * so the only JSON dependency is {@code jackson-databind}. Writes are atomic: a temp file is written
 * and then moved into place, so a crash mid-write cannot corrupt an existing track record.
 */
public final class JsonPaperStateStore implements PaperStateStore {

    private final Path path;
    private final ObjectMapper mapper = new ObjectMapper();

    public JsonPaperStateStore(Path path) {
        this.path = path;
    }

    @Override
    public Optional<PaperState> load() {
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            byte[] bytes = Files.readAllBytes(path);
            if (bytes.length == 0) {
                return Optional.empty();
            }
            return Optional.of(fromJson(mapper.readTree(bytes)));
        } catch (IOException e) {
            throw new UncheckedIOException("failed reading paper state " + path, e);
        }
    }

    @Override
    public void save(PaperState state) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            byte[] bytes = mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(toJson(state));
            Files.write(tmp, bytes);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("failed writing paper state " + path, e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Serialization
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

        java.util.List<Trade> trades = new java.util.ArrayList<>();
        for (JsonNode n : root.withArray("trades")) {
            Instrument instrument = Instrument.of(n.get("symbol").asText());
            trades.add(new Trade(instrument,
                    LocalDate.parse(n.get("entryDate").asText()), bd(n.get("entryPrice")),
                    LocalDate.parse(n.get("exitDate").asText()), bd(n.get("exitPrice")),
                    n.get("quantity").asInt(), money(n.get("netPnl")), n.get("exitReason").asText()));
        }

        java.util.List<EquityPoint> curve = new java.util.ArrayList<>();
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
