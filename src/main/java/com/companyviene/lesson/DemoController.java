package com.companyviene.lesson;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DemoController {
    private final JdbcTemplate db;

    public DemoController(JdbcTemplate db) {
        this.db = db;
    }

    record Profile(String name, LocalDate birthday) {}
    record Input(String street, String city, String postalCode, String country) {}
    record Address(long id, String street, String city, String postalCode, String country, boolean primary) {}

    static class Problem extends RuntimeException {
        final int status;
        final String field;

        Problem(int status, String field, String message) {
            super(message);
            this.status = status;
            this.field = field;
        }
    }

    @ExceptionHandler(Problem.class)
    ResponseEntity<?> handle(Problem problem) {
        return ResponseEntity.status(problem.status)
            .body(Map.of("message", problem.getMessage(), "field", problem.field));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> invalidBody() {
        return ResponseEntity.badRequest().body(Map.of("message", "Corps JSON ou date invalide.", "field", ""));
    }

    @ModelAttribute
    void checkSession(HttpServletRequest request, @RequestHeader(value="X-Demo", defaultValue="") String scenario)
            throws InterruptedException {
        if (request.getRequestURI().equals("/api/session")) return;
        HttpSession session = request.getSession(false);
        if (session == null || session.getAttribute("demo") == null)
            throw new Problem(401, "", "Connectez-vous pour continuer.");
        switch (scenario) {
            case "slow" -> Thread.sleep(3000);
            case "400" -> throw new Problem(400, "postalCode", "Code postal refusé.");
            case "401" -> {
                session.invalidate();
                throw new Problem(401, "", "Session expirée.");
            }
            case "409" -> throw new Problem(409, "", "Conflit de modification.");
            case "500" -> throw new Problem(500, "", "Service indisponible.");
        }
    }

    @PostMapping("/session")
    Profile login(HttpSession session) {
        session.setAttribute("demo", true);
        return profile();
    }

    @DeleteMapping("/session")
    void logout(HttpSession session) {
        session.invalidate();
    }

    @GetMapping("/profile")
    Profile profile() {
        return db.queryForObject("SELECT name, birthday FROM demo_profile WHERE id=1",
            (rs, i) -> new Profile(rs.getString(1), rs.getObject(2, LocalDate.class)));
    }

    @PutMapping("/profile")
    Profile update(@RequestBody Profile profile) {
        String name = required(profile.name(), "name", 80);
        if (profile.birthday() == null || profile.birthday().isAfter(LocalDate.now()))
            throw new Problem(400, "birthday", "Date de naissance invalide.");
        db.update("UPDATE demo_profile SET name=?, birthday=? WHERE id=1", name, profile.birthday());
        return new Profile(name, profile.birthday());
    }

    @GetMapping("/addresses")
    List<Address> addresses() {
        return db.query("SELECT * FROM demo_address ORDER BY id", (rs, i) ->
            new Address(rs.getLong("id"), rs.getString("street"), rs.getString("city"),
                rs.getString("postal_code"), rs.getString("country"), rs.getBoolean("is_primary")));
    }

    private String required(String value, String field, int max) {
        String clean = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (clean.isEmpty() || clean.length() > max)
            throw new Problem(400, field, "Longueur attendue entre 1 et " + max + " caractères.");
        return clean;
    }

    // One demo customer per installation. Serialize all writes to their address book.
    private void lockCustomer() {
        db.queryForObject("SELECT id FROM demo_profile WHERE id=1 FOR UPDATE", Integer.class);
    }

    @PostMapping("/addresses")
    @Transactional
    public List<Address> create(@RequestBody Input input) {
        String street = required(input.street(), "street", 120);
        String city = required(input.city(), "city", 80);
        String country = required(input.country(), "country", 2);
        String postal = required(input.postalCode(), "postalCode", 5);
        if (!List.of("FR", "BE").contains(country))
            throw new Problem(400, "country", "Pays non disponible.");
        if (!postal.matches(country.equals("FR") ? "[0-9]{5}" : "[0-9]{4}"))
            throw new Problem(400, "postalCode", "Code postal invalide pour ce pays.");

        lockCustomer();
        var current = addresses();
        if (current.size() >= 5) throw new Problem(409, "", "Limite de cinq adresses atteinte.");
        for (var a : current) {
            if (a.street().equalsIgnoreCase(street) && a.city().equalsIgnoreCase(city)
                    && a.country().equals(country) && a.postalCode().equals(postal))
                throw new Problem(409, "", "Cette adresse existe déjà.");
        }
        db.update("INSERT INTO demo_address(street, city, postal_code, country, is_primary) VALUES (?,?,?,?,?)",
            street, city, postal, country, current.isEmpty());
        return addresses();
    }

    @PutMapping("/addresses/{id}/primary")
    @Transactional
    public List<Address> select(@PathVariable long id) {
        lockCustomer();
        if (addresses().stream().noneMatch(a -> a.id() == id))
            throw new Problem(404, "", "Adresse introuvable.");
        db.update("UPDATE demo_address SET is_primary = (id = ?)", id);
        return addresses();
    }

    @DeleteMapping("/addresses/{id}")
    @Transactional
    public List<Address> delete(@PathVariable long id) {
        lockCustomer();
        var current = addresses();
        Address target = current.stream().filter(a -> a.id() == id).findFirst()
            .orElseThrow(() -> new Problem(404, "", "Adresse introuvable."));
        if (target.primary() && current.size() > 1)
            throw new Problem(409, "", "Choisissez une autre adresse principale avant la suppression.");
        db.update("DELETE FROM demo_address WHERE id=?", id);
        return addresses();
    }

    @PostMapping("/reset")
    @Transactional
    public Profile reset() {
        lockCustomer();
        db.update("DELETE FROM demo_address");
        return update(new Profile("Camille Martin", LocalDate.of(2001, 6, 15)));
    }
}
