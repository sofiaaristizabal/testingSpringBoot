package com.sindocker.sindocker.mediano.dao;

import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.sindocker.sindocker.mediano.models.Mediano;

import java.util.Optional;

@DataJpaTest //@DataJpaTest is a "slice" annotation. Instead of loading the FULL Spring context it loads ONLY: JPA repositories ,Entity classes, dataSource (H2 in-memory by default), Hibernate / EntityManager
@ActiveProfiles("test") // @ActiveProfiles("test") tells Spring: "use application-test.yml" That file configures H2 instead of PostgreSQL.
class IMedianoDaoTest {

    //PRUEBAS DE INTEGRACIÓN
    //El punto de este test es que el verdadero repositorio haga bien llamadas a las base de datos
    @Autowired // Here @Autowired is correct — we WANT Spring to inject  the REAL repository bean, not a mock.
    private IMedianoDao medianoDao;


    // TestEntityManager is a test-only wrapper round JPA's
    // EntityManager. It lets you:
    //   - .persist(entity)  → insert directly, bypassing the repository
    //   - .flush()          → force SQL to be sent to the DB now
    //   - .find()           → look up an entity directly
    //
    // WHY USE THIS instead of medianoDao.save()?
    // Because we want to TEST what medianoDao.findXxx() returns.
    // If we used medianoDao.save() to set up AND medianoDao.findXxx()
    // to query, we'd be testing both at once — if something fails,
    // we don't know which one is wrong.
    // Using TestEntityManager to INSERT and repository to SELECT
    // keeps each test focused on one thing.

    @Autowired
    private TestEntityManager em;


    // ── TEST 1 ───────────────────────────────────────────────
    // WHAT: findMedianoByName() returns the right entity
    // WHY:  This is a CUSTOM query method. Spring Data generates
    //       SQL from the method name. We must verify it generates
    //       the RIGHT SQL and returns the RIGHT result.
    //       A typo in the method name ("findMedianoByNme") would
    //       cause Spring to fail at startup — but a wrong column
    //       name ("findMedianoByNombre") would only fail at runtime.
    // ─────────────────────────────────────────────────────────
    @Test
    void findMedianoByName_shouldReturnMediano_whenNameExists() {
        // ARRANGE — insert directly into H2 using TestEntityManager
        Mediano mediano = new Mediano();
        mediano.setName("Carlos");
        mediano.setHeight(120);
        mediano.setEmail("carlos@test.com");
        // persist() sends the INSERT to the DB immediately
        // (well, to the transaction — flush() sends it for real)
        em.persist(mediano);
        em.flush(); // force the INSERT to execute now

        // ACT — now test the REAL query method
        Optional<Mediano> result = medianoDao.findMedianoByName("Carlos");

        // ASSERT
        assertTrue(result.isPresent(), "Should find a mediano with name 'Carlos'");
        assertEquals("Carlos", result.get().getName());
        assertEquals(120L, result.get().getHeight());
    }


    // ── TEST 2 ───────────────────────────────────────────────
    // WHAT: findMedianoByName() returns empty Optional when name is unknown
    // WHY:  In ServiceMediano.addMediano(), the result is checked
    //       with .orElse(null). If the DAO returned null instead
    //       of Optional.empty(), the service logic would break.
    //       This test proves the DAO contract: always returns Optional.
    // ─────────────────────────────────────────────────────────
    @Test
    void findMedianoByName_shouldReturnEmpty_whenNameDoesNotExist() {
        // No ARRANGE needed — the H2 DB starts empty

        // ACT
        Optional<Mediano> result = medianoDao.findMedianoByName("DoesNotExist");

        // ASSERT
        assertFalse(result.isPresent());
    }


    // ── TEST 3 ───────────────────────────────────────────────
    // WHAT: save() assigns a UUID automatically
    // WHY:  Mediano uses @GeneratedValue(strategy = UUID).
    //       If the UUID generation breaks (wrong strategy, missing
    //       config), every save() fails with a constraint violation.
    //       This test verifies the generation actually works with H2.
    // ─────────────────────────────────────────────────────────
    @Test
    void save_shouldAssignId_whenPersisting() {
        // ARRANGE
        Mediano mediano = new Mediano();
        mediano.setName("Ana");
        mediano.setHeight(110);
        mediano.setEmail("ana@test.com");

        // ACT — use the repository's save() this time
        // We're testing save() itself, so this is intentional
        Mediano saved = medianoDao.save(mediano);

        // ASSERT
        // The ID must not be null — Hibernate/H2 must have generated a UUID
        assertNotNull(saved.getId(), "UUID should be generated after save");
        // UUIDs have a specific format: 8-4-4-4-12 hex chars with dashes
        // This regex validates the UUID format
        assertTrue(saved.getId().matches(
                        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"),
                "ID should be a valid UUID"
        );
    }


    // ── TEST 4 ───────────────────────────────────────────────
    // WHAT: findAll() returns all persisted medianos
    // WHY:  Verifies the most basic repository operation works.
    //       Also confirms that two separate saves don't interfere.
    // ─────────────────────────────────────────────────────────
    @Test
    void findAll_shouldReturnAllMedianos_whenMultipleExist() {
        // ARRANGE — insert two medianos
        Mediano m1 = new Mediano();
        m1.setName("Carlos");
        m1.setHeight(120);
        m1.setEmail("carlos@test.com");
        em.persist(m1);

        Mediano m2 = new Mediano();
        m2.setName("Ana");
        m2.setHeight(110);
        m2.setEmail("ana@test.com");
        em.persist(m2);

        em.flush();

        // ACT
        var all = medianoDao.findAll();

        // ASSERT — exactly 2 results
        assertEquals(2, all.size());
    }
}