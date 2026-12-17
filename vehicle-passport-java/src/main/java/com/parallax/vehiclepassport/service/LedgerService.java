package com.parallax.vehiclepassport.service;

import com.parallax.vehiclepassport.crypto.EthSignature;
import com.parallax.vehiclepassport.crypto.Keccak256;
import com.parallax.vehiclepassport.model.AppendResult;
import com.parallax.vehiclepassport.model.CorrectionRequest;
import com.parallax.vehiclepassport.model.LedgerEntry;
import com.parallax.vehiclepassport.model.ReadingRequest;
import com.parallax.vehiclepassport.model.TimelineEntry;
import com.parallax.vehiclepassport.model.VerifyReport;
import com.parallax.vehiclepassport.repository.IssuerRepository;
import com.parallax.vehiclepassport.repository.LedgerRepository;
import com.parallax.vehiclepassport.repository.LedgerRepository.Head;
import com.parallax.vehiclepassport.rules.LedgerHasher;
import com.parallax.vehiclepassport.rules.SignedMessages;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Java replacement for the VehiclePassport.sol smart contract.
 * It enforces the same rules the contract did:
 *   - only approved issuers can write
 *   - a reading lower than an earlier verified one is FLAGGED (kept, never rejected or overwritten)
 *   - a correction points to the original entry and never changes it
 *   - records are append-only
 * and adds a hash chain so any later edit of the database is detectable.
 */
@Service
public class LedgerService {

    private static final Pattern HASH32 = Pattern.compile("^0x[0-9a-fA-F]{64}$");
    private static final long MAX_CLOCK_SKEW_SECONDS = 600;

    private final LedgerRepository ledger;
    private final IssuerRepository issuers;

    public LedgerService(LedgerRepository ledger, IssuerRepository issuers) {
        this.ledger = ledger;
        this.issuers = issuers;
    }

    // ------------------------------------------------------------------ writing

    /** Equivalent of contract.addReading(...). */
    @Transactional
    public AppendResult addReading(ReadingRequest req) {
        String vinHash = hash32(req.vinHash(), "vinHash");
        String evidenceHash = hash32(req.evidenceHash(), "evidenceHash");
        if (req.km() == null || req.km() < 0) {
            throw ApiException.badRequest("km must be a whole number, 0 or more");
        }
        long issuedAt = freshTimestamp(req.issuedAt());
        String message = SignedMessages.reading(vinHash, req.km(), evidenceHash, issuedAt);
        String issuer = approvedSigner(message, req.signature());
        return append(vinHash, req.km(), issuer, evidenceHash, issuedAt, req.signature(), false, 0);
    }

    /** Equivalent of contract.addCorrection(...). */
    @Transactional
    public AppendResult addCorrection(CorrectionRequest req) {
        String vinHash = hash32(req.vinHash(), "vinHash");
        String evidenceHash = hash32(req.evidenceHash(), "evidenceHash");
        if (req.km() == null || req.km() < 0) {
            throw ApiException.badRequest("km must be a whole number, 0 or more");
        }
        if (req.originalIndex() == null || req.originalIndex() < 0) {
            throw ApiException.badRequest("No such entry");
        }
        long issuedAt = freshTimestamp(req.issuedAt());
        String message = SignedMessages.correction(vinHash, req.originalIndex(), req.km(), evidenceHash, issuedAt);
        String issuer = approvedSigner(message, req.signature());
        return append(vinHash, req.km(), issuer, evidenceHash, issuedAt, req.signature(), true, req.originalIndex());
    }

    /**
     * Adds ONE entry to the ledger. Must run inside a transaction.
     * Passing signature = null is only used for the demo seed data.
     */
    private AppendResult append(String vinHash, long km, String issuer, String evidenceHash, long issuedAt,
                                String signature, boolean isCorrection, int correctsIndex) {
        // 1) lock the head so only one writer at a time can extend the chain
        Head head = ledger.lockHead();

        int idx = ledger.countForVin(vinHash);
        boolean flagged = false;
        if (isCorrection) {
            if (correctsIndex >= idx) {
                throw ApiException.badRequest("No such entry");
            }
        } else {
            flagged = km < ledger.maxVerifiedKm(vinHash);
        }

        // 2) build the new entry, linked to the previous one by prev_hash
        long id = head.height() + 1;
        String sig = signature != null ? signature : "SEED-" + id;
        LedgerEntry draft = new LedgerEntry(id, vinHash, idx, km, issuer, evidenceHash, flagged, isCorrection,
                correctsIndex, Instant.now().getEpochSecond(), issuedAt, sig, head.lastHash(), "");
        LedgerEntry entry = draft.withEntryHash(LedgerHasher.compute(draft));

        // 3) save it and move the head forward
        ledger.insert(entry);
        ledger.updateHead(id, entry.entryHash());
        return new AppendResult(entry.entryHash(), idx, flagged);
    }

    // ------------------------------------------------------------------ reading

    /** A vehicle's full timeline, shaped for the UI. */
    public List<TimelineEntry> timeline(String vinHash) {
        String h = hash32(vinHash, "vinHash");
        Map<String, String> names = issuers.findAll();
        List<TimelineEntry> out = new ArrayList<>();
        for (LedgerEntry e : ledger.findByVin(h)) {
            out.add(new TimelineEntry(e.idx(), e.km(), names.getOrDefault(e.issuer(), e.issuer()), e.issuer(),
                    e.flagged(), e.isCorrection(), e.evidenceHash(), e.createdAt(), e.correctsIndex()));
        }
        return out;
    }

    /** Raw entries of one vehicle (used by the analysis service). */
    public List<LedgerEntry> entries(String vinHash) {
        return ledger.findByVin(hash32(vinHash, "vinHash"));
    }

    // ------------------------------------------------------------------ tamper check

    /**
     * Replays the WHOLE ledger from the first entry and checks:
     *  - every entry's hash matches its contents and links to the one before it
     *  - the ledger head matches the last entry (so deleting the newest rows is caught too)
     *  - the flagging rules were followed for every vehicle
     *  - every issuer signature really belongs to the issuer written in the row
     */
    public VerifyReport verifyLedger() {
        List<LedgerEntry> all = ledger.findAll();
        Head head = ledger.readHead();
        List<String> problems = new ArrayList<>();
        boolean hashChainOk = true;
        boolean rulesOk = true;
        int sigChecked = 0;
        int sigOk = 0;
        int seedEntries = 0;

        String expectedPrev = LedgerRepository.ZERO_HASH;
        long expectedId = 1;
        Map<String, long[]> perVin = new HashMap<>(); // vinHash -> {count, maxKm}

        for (LedgerEntry e : all) {
            String label = "Entry #" + e.id();

            if (e.id() != expectedId) {
                problems.add(label + ": entry number " + expectedId + " is missing (a row was deleted).");
                hashChainOk = false;
            }
            if (!e.prevHash().equals(expectedPrev)) {
                problems.add(label + ": does not link to the entry before it.");
                hashChainOk = false;
            }
            if (!LedgerHasher.compute(e).equals(e.entryHash())) {
                problems.add(label + ": contents do not match the stored hash (the row was edited).");
                hashChainOk = false;
            }
            expectedPrev = e.entryHash();
            expectedId = e.id() + 1;

            // replay the flagging rules for this vehicle
            long[] state = perVin.computeIfAbsent(e.vinHash(), k -> new long[] {0, 0});
            if (e.idx() != state[0]) {
                problems.add(label + ": position " + e.idx() + " in the vehicle timeline should be " + state[0] + ".");
                rulesOk = false;
            }
            if (e.isCorrection()) {
                if (e.flagged() || e.correctsIndex() < 0 || e.correctsIndex() >= state[0]) {
                    problems.add(label + ": invalid correction.");
                    rulesOk = false;
                }
            } else {
                boolean shouldFlag = e.km() < state[1];
                if (e.flagged() != shouldFlag) {
                    problems.add(label + ": flag does not match the rule (lower reading must be flagged).");
                    rulesOk = false;
                }
                if (!shouldFlag) {
                    state[1] = e.km();
                }
            }
            state[0]++;

            // check the issuer's signature
            if (e.signature().startsWith("SEED-")) {
                seedEntries++;
            } else {
                sigChecked++;
                String message = e.isCorrection()
                        ? SignedMessages.correction(e.vinHash(), e.correctsIndex(), e.km(), e.evidenceHash(), e.issuedAt())
                        : SignedMessages.reading(e.vinHash(), e.km(), e.evidenceHash(), e.issuedAt());
                boolean good;
                try {
                    good = EthSignature.recoverAddress(message, e.signature()).equals(e.issuer());
                } catch (IllegalArgumentException ex) {
                    good = false;
                }
                if (good) {
                    sigOk++;
                } else {
                    problems.add(label + ": signature does not match the issuer.");
                }
            }
        }

        long expectedHeight = all.isEmpty() ? 0 : all.get(all.size() - 1).id();
        String expectedLast = all.isEmpty() ? LedgerRepository.ZERO_HASH : all.get(all.size() - 1).entryHash();
        if (head.height() != expectedHeight || !head.lastHash().equals(expectedLast)) {
            problems.add("Ledger head does not match the last entry (rows were removed from the end).");
            hashChainOk = false;
        }

        List<String> shown = problems.size() > 20 ? problems.subList(0, 20) : problems;
        return new VerifyReport(problems.isEmpty(), all.size(), hashChainOk, rulesOk,
                sigChecked, sigOk, seedEntries, new ArrayList<>(shown));
    }

    // ------------------------------------------------------------------ demo data

    /** The approved issuers = Hardhat's default test accounts #1 to #7 (same as the old project). */
    private static final String[][] ISSUERS = {
        {"0x70997970c51812dc3a010c7d01b50e0d17dc79c8", "Sunrise Hyundai"},
        {"0x3c44cdddb6a900fa2b585dd299e03d12fa4293bc", "Metro Maruti"},
        {"0x90f79bf6eb2c4f870365e785982e1f101e93b906", "Prime Tata"},
        {"0x15d34aaf54267db7d7c367839aaf71a00a2c6a65", "Raj Auto Works"},
        {"0x9965507d1a55bcc2695c58ba16fb37d819b0a4dc", "SafeGuard General Insurance"},
        {"0x976ea74026e726554db657fa54763abd0c3a0aa9", "TrustCheck Inspections"},
        {"0x14dc79964da2c08b23698b3d3cc7ca32193d9955", "AutoVerify Inspections"},
    };

    /** Demo cars: VIN -> { {issuerNumber, km}, ... }  (same data as the old scripts/deploy.js). */
    private static Map<String, int[][]> demoCars() {
        Map<String, int[][]> cars = new LinkedHashMap<>();
        // rollback
        cars.put("MA1ABCDEFGA91742", new int[][] {
            {0, 12}, {0, 5900}, {0, 11200}, {4, 20500}, {3, 19900}, {3, 44300}, {5, 71800}, {6, 55310}});
        // thin history
        cars.put("MA3ABCDEFXC30517", new int[][] {
            {1, 18}, {1, 5400}, {1, 10900}, {1, 24100}, {5, 52600}});
        // clean
        cars.put("MATABCDEFXF77203", new int[][] {
            {2, 9}, {2, 6100}, {2, 12400}, {4, 16700}, {3, 23900}, {2, 31200}, {5, 40500}, {2, 46800}, {5, 52300}});
        return cars;
    }

    /** Makes sure the approved issuers exist. Safe to call on every start. */
    @Transactional
    public void ensureIssuers() {
        for (String[] i : ISSUERS) {
            issuers.insertIfMissing(i[0], i[1]);
        }
    }

    /** Fills the ledger with the three demo cars, but only if the ledger is empty. */
    @Transactional
    public boolean seedDemoDataIfEmpty() {
        if (ledger.lockHead().height() > 0) {
            return false;
        }
        long now = Instant.now().getEpochSecond();
        for (Map.Entry<String, int[][]> car : demoCars().entrySet()) {
            String vin = car.getKey();
            String vinHash = Keccak256.hashUtf8ToHex(vin);
            for (int[] row : car.getValue()) {
                String issuer = ISSUERS[row[0]][0];
                int km = row[1];
                // same evidence text the old deploy script used, so the integrity check can recompute it
                String evidenceHash = Keccak256.hashUtf8ToHex(vin + "-" + km + "-evidence");
                append(vinHash, km, issuer, evidenceHash, now, null, false, 0);
            }
        }
        return true;
    }

    /** Wipes the ledger and loads the demo data again (the old `npm run reset`). */
    @Transactional
    public void resetDemo() {
        ledger.clearAll();
        ensureIssuers();
        seedDemoDataIfEmpty();
    }

    // ------------------------------------------------------------------ helpers

    private static String hash32(String value, String field) {
        if (value == null || !HASH32.matcher(value).matches()) {
            throw ApiException.badRequest(field + " must be 0x followed by 64 hex characters");
        }
        return value.toLowerCase();
    }

    private static long freshTimestamp(Long issuedAt) {
        if (issuedAt == null) {
            throw ApiException.badRequest("issuedAt is required");
        }
        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - issuedAt) > MAX_CLOCK_SKEW_SECONDS) {
            throw ApiException.badRequest("Signature expired - please sign again (check your computer clock).");
        }
        return issuedAt;
    }

    /** Works out who signed the message and checks they are on the approved list. */
    private String approvedSigner(String message, String signature) {
        if (signature == null) {
            throw ApiException.badRequest("signature is required");
        }
        String signer;
        try {
            signer = EthSignature.recoverAddress(message, signature);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Invalid signature");
        }
        if (issuers.findName(signer).isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Not an approved issuer");
        }
        return signer;
    }
}
