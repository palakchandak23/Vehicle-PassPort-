package com.parallax.vehiclepassport.repository;

import com.parallax.vehiclepassport.model.LedgerEntry;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** All SQL for the ledger lives here. Every method is one JDBC statement. */
@Repository
public class LedgerRepository {

    public static final String ZERO_HASH = "0x" + "0".repeat(64);

    /** The ledger's current length and the hash of its newest entry. */
    public record Head(long height, String lastHash) {}

    private final JdbcTemplate jdbc;

    public LedgerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Turns one row of the ResultSet into one LedgerEntry object.
    private static final RowMapper<LedgerEntry> ENTRY_MAPPER = (rs, rowNum) -> new LedgerEntry(
            rs.getLong("id"),
            rs.getString("vin_hash"),
            rs.getInt("idx"),
            rs.getLong("km"),
            rs.getString("issuer"),
            rs.getString("evidence_hash"),
            rs.getBoolean("flagged"),
            rs.getBoolean("is_correction"),
            rs.getInt("corrects_index"),
            rs.getLong("created_at"),
            rs.getLong("issued_at"),
            rs.getString("signature"),
            rs.getString("prev_hash"),
            rs.getString("entry_hash"));

    private static final String SELECT_ENTRIES =
            "SELECT id, vin_hash, idx, km, issuer, evidence_hash, flagged, is_correction, corrects_index, "
                    + "created_at, issued_at, signature, prev_hash, entry_hash FROM ledger_entries";

    /** Reads the head and LOCKS it until the surrounding transaction ends (SELECT ... FOR UPDATE). */
    public Head lockHead() {
        return jdbc.queryForObject(
                "SELECT height, last_hash FROM ledger_head WHERE id = 1 FOR UPDATE",
                (rs, rowNum) -> new Head(rs.getLong("height"), rs.getString("last_hash")));
    }

    /** Reads the head without locking. */
    public Head readHead() {
        return jdbc.queryForObject(
                "SELECT height, last_hash FROM ledger_head WHERE id = 1",
                (rs, rowNum) -> new Head(rs.getLong("height"), rs.getString("last_hash")));
    }

    public void updateHead(long height, String lastHash) {
        jdbc.update("UPDATE ledger_head SET height = ?, last_hash = ? WHERE id = 1", height, lastHash);
    }

    public void insert(LedgerEntry e) {
        jdbc.update(
                "INSERT INTO ledger_entries (id, vin_hash, idx, km, issuer, evidence_hash, flagged, "
                        + "is_correction, corrects_index, created_at, issued_at, signature, prev_hash, entry_hash) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                e.id(), e.vinHash(), e.idx(), e.km(), e.issuer(), e.evidenceHash(), e.flagged(),
                e.isCorrection(), e.correctsIndex(), e.createdAt(), e.issuedAt(), e.signature(),
                e.prevHash(), e.entryHash());
    }

    /** One vehicle's records, oldest first. */
    public List<LedgerEntry> findByVin(String vinHash) {
        return jdbc.query(SELECT_ENTRIES + " WHERE vin_hash = ? ORDER BY idx", ENTRY_MAPPER, vinHash);
    }

    /** The whole ledger, oldest first. */
    public List<LedgerEntry> findAll() {
        return jdbc.query(SELECT_ENTRIES + " ORDER BY id", ENTRY_MAPPER);
    }

    public int countForVin(String vinHash) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries WHERE vin_hash = ?", Integer.class, vinHash);
        return n == null ? 0 : n;
    }

    /** Highest km among the vehicle's normal (not flagged, not correction) readings; 0 if none. */
    public long maxVerifiedKm(String vinHash) {
        Long v = jdbc.queryForObject(
                "SELECT COALESCE(MAX(km), 0) FROM ledger_entries "
                        + "WHERE vin_hash = ? AND flagged = FALSE AND is_correction = FALSE",
                Long.class, vinHash);
        return v == null ? 0 : v;
    }

    /** Demo reset only. The app never deletes ledger rows otherwise. */
    public void clearAll() {
        jdbc.update("DELETE FROM ledger_entries");
        jdbc.update("UPDATE ledger_head SET height = 0, last_hash = ? WHERE id = 1", ZERO_HASH);
    }
}
