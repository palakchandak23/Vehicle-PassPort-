package com.parallax.vehiclepassport.repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Reads and writes the `issuers` table (the allow-list of approved issuers). */
@Repository
public class IssuerRepository {

    private final JdbcTemplate jdbc;

    public IssuerRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** address (lowercase) -> issuer name */
    public Map<String, String> findAll() {
        List<String[]> rows = jdbc.query(
                "SELECT address, name FROM issuers ORDER BY name",
                (rs, rowNum) -> new String[] {rs.getString("address"), rs.getString("name")});
        Map<String, String> out = new LinkedHashMap<>();
        for (String[] r : rows) {
            out.put(r[0], r[1]);
        }
        return out;
    }

    public Optional<String> findName(String address) {
        List<String> names = jdbc.query(
                "SELECT name FROM issuers WHERE address = ?",
                (rs, rowNum) -> rs.getString("name"),
                address);
        return names.isEmpty() ? Optional.empty() : Optional.of(names.get(0));
    }

    /** Adds the issuer if it is not there yet. */
    public void insertIfMissing(String address, String name) {
        jdbc.update("INSERT IGNORE INTO issuers (address, name) VALUES (?, ?)", address, name);
    }
}
