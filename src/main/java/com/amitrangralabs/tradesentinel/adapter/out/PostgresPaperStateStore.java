package com.amitrangralabs.tradesentinel.adapter.out;

import com.amitrangralabs.tradesentinel.domain.object.PaperState;
import com.amitrangralabs.tradesentinel.port.PaperStateStore;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.net.URLDecoder;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/**
 * Database-backed {@link PaperStateStore}: the whole snapshot is stored as one JSON document in a
 * single Postgres row, keyed by account id. This is the store to use on a Render cron job, whose
 * filesystem is wiped between runs — the track record lives in the database instead, so it survives
 * and accumulates day after day.
 *
 * <p>A connection is opened per operation (a once-a-day job needs no pool), and the table is created
 * on first use. Serialization is shared with the file store via {@link PaperStateJson}.
 */
public final class PostgresPaperStateStore implements PaperStateStore {

    private static final String DDL = """
            CREATE TABLE IF NOT EXISTS paper_state (
                id         TEXT PRIMARY KEY,
                state      TEXT NOT NULL,
                updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )""";

    private final String jdbcUrl;
    private final String user;
    private final String password;
    private final String id;
    private final PaperStateJson json = new PaperStateJson();

    public PostgresPaperStateStore(String jdbcUrl, String user, String password, String id) {
        this.jdbcUrl = jdbcUrl;
        this.user = user;
        this.password = password;
        this.id = id;
    }

    /**
     * Build the store from a connection string, accepting either a JDBC URL
     * ({@code jdbc:postgresql://host:port/db}) or a platform URL as Render provides it
     * ({@code postgresql://user:password@host:port/db}).
     */
    public static PostgresPaperStateStore fromDatabaseUrl(String databaseUrl, String accountId) {
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalArgumentException("database URL required for the Postgres paper-state store");
        }
        String url = databaseUrl.trim();
        if (url.startsWith("jdbc:")) {
            return new PostgresPaperStateStore(url, null, null, accountId);
        }

        // postgres://user:password@host[:port]/db?params  ->  jdbc:postgresql://host[:port]/db  + creds
        URI uri = URI.create(url);
        String host = uri.getHost();
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String db = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
        String jdbc = "jdbc:postgresql://" + host + ":" + port + "/" + db;
        if (uri.getQuery() != null && !uri.getQuery().isBlank()) {
            jdbc = jdbc + "?" + uri.getQuery();
        }

        String user = null;
        String password = null;
        String userInfo = uri.getUserInfo();
        if (userInfo != null && !userInfo.isBlank()) {
            int colon = userInfo.indexOf(':');
            if (colon >= 0) {
                user = decode(userInfo.substring(0, colon));
                password = decode(userInfo.substring(colon + 1));
            } else {
                user = decode(userInfo);
            }
        }
        return new PostgresPaperStateStore(jdbc, user, password, accountId);
    }

    // Package-private accessors for the connection-string parsing test.
    String jdbcUrl() {
        return jdbcUrl;
    }

    String user() {
        return user;
    }

    String password() {
        return password;
    }

    @Override
    public Optional<PaperState> load() {
        try (Connection c = connect()) {
            ensureSchema(c);
            try (PreparedStatement ps = c.prepareStatement("SELECT state FROM paper_state WHERE id = ?")) {
                ps.setString(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(json.deserialize(rs.getString(1)));
                    }
                    return Optional.empty();
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed reading paper state from Postgres", e);
        }
    }

    @Override
    public void save(PaperState state) {
        try (Connection c = connect()) {
            ensureSchema(c);
            try (PreparedStatement ps = c.prepareStatement("""
                    INSERT INTO paper_state (id, state, updated_at) VALUES (?, ?, now())
                    ON CONFLICT (id) DO UPDATE SET state = EXCLUDED.state, updated_at = now()""")) {
                ps.setString(1, id);
                ps.setString(2, json.serialize(state));
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("failed writing paper state to Postgres", e);
        }
    }

    private Connection connect() throws SQLException {
        return (user == null)
                ? DriverManager.getConnection(jdbcUrl)
                : DriverManager.getConnection(jdbcUrl, user, password);
    }

    private static void ensureSchema(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(DDL);
        }
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }
}
