package com.sindocker.sindocker.mediano.controller;

// ─────────────────────────────────────────────────────────────
// @SpringBootTest loads the COMPLETE application context:
//   - All beans (controllers, services, repos)
//   - The full web layer
//   - H2 database (because of @ActiveProfiles("test"))
//
// This is the most expensive test type — use it sparingly,
// only for testing the full request-to-response cycle.
//
// WebEnvironment.MOCK = Spring starts a FAKE servlet environment.
// No real TCP port is opened. Requests go through MockMvc.
// This is faster than RANDOM_PORT (which starts a real Tomcat).
// Use MOCK when you're testing with MockMvc.
// Use RANDOM_PORT when you need TestRestTemplate (real HTTP).
// ─────────────────────────────────────────────────────────────
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// ── MockMvc ──────────────────────────────────────────────────
// MockMvc is the testing tool for HTTP in Spring.
// It lets you build fake HTTP requests and assert on responses
// without starting a real server. Think of it as a fake browser
// that talks directly to your controllers.
// ─────────────────────────────────────────────────────────────
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;

// These are the builder methods used to construct requests and assertions:
//   MockMvcRequestBuilders.post(), .get()
//   MockMvcResultMatchers.status(), .jsonPath(), .content()
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// MediaType.APPLICATION_JSON = the "Content-Type: application/json" header
import org.springframework.http.MediaType;

// Jackson converts Java objects → JSON strings (for request bodies)
// and JSON strings → Java objects (for parsing responses)
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

// ── @Transactional ───────────────────────────────────────────
// Placing @Transactional on the TEST CLASS means each @Test
// method runs inside its own transaction that is ROLLED BACK
// after the test finishes.
//
// This gives you database isolation between tests:
//   Test 1: POST /api/medianos/ with name "Carlos" → saved → ROLLBACK
//   Test 2: POST /api/medianos/ with name "Carlos" → saved → ROLLBACK
//           (no conflict! Test 1's data was rolled back)
//
// Without @Transactional, you'd need to clean the DB manually
// after each test (e.g. with @AfterEach + medianoDao.deleteAll()).
// ─────────────────────────────────────────────────────────────
import org.springframework.transaction.annotation.Transactional;

import com.sindocker.sindocker.mediano.dto.MedianoDTO;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc   // creates and injects MockMvc automatically
@ActiveProfiles("test") // use H2 instead of PostgreSQL
@Transactional          // roll back DB after each test
class ControllerTest {

    // Spring injects the real MockMvc, pre-configured to talk
    // to your real controllers, with your real filters/interceptors
    @Autowired
    private MockMvc mockMvc;

    // ObjectMapper serializes/deserializes JSON.
    // We use it to convert MedianoDTO → JSON string for request bodies.
    @Autowired
    private ObjectMapper objectMapper;


    // ── TEST 1 ───────────────────────────────────────────────
    // WHAT: GET /api/medianos/ returns 200 with empty array
    // WHY:  The very first check — does the endpoint exist?
    //       Does it respond at all? Is the JSON format an array?
    //       Catches missing @RequestMapping, wrong URL, etc.
    // ─────────────────────────────────────────────────────────
    @Test
    void getMedianos_shouldReturn200_withEmptyList() throws Exception {
        // perform() → sends the fake HTTP request
        // get("/api/medianos/") → HTTP GET to that URL
        // .andExpect() → assertions on the response
        // status().isOk() → HTTP 200
        // content().json("[]") → body is exactly the JSON array "[]"
        mockMvc.perform(get("/api/medianos/"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }


    // ── TEST 2 ───────────────────────────────────────────────
    // WHAT: POST /api/medianos/ with valid data returns 200
    // WHY:  The happy path. A valid mediano must be accepted.
    //       Also tests that the response has no body crashes.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn200_whenValidRequest() throws Exception {
        // ARRANGE — build the DTO and serialize it to JSON
        MedianoDTO dto = new MedianoDTO("Carlos", 120, "carlos@test.com");

        // objectMapper.writeValueAsString() converts:
        //   MedianoDTO("Carlos", 120, "carlos@test.com")
        //   → {"nombre":"Carlos","altura":120,"email":"carlos@test.com"}
        String json = objectMapper.writeValueAsString(dto);

        // ACT + ASSERT
        mockMvc.perform(
                        // post() → HTTP POST
                        post("/api/medianos/")
                                // contentType() sets Content-Type header
                                // The controller's @RequestBody needs this to deserialize JSON
                                .contentType(MediaType.APPLICATION_JSON)
                                // content() sets the request body
                                .content(json)
                )
                .andExpect(status().isOk());
        // ResponseEntity.ok().build() = 200 with no body → we just check status
    }


    // ── TEST 3 ───────────────────────────────────────────────
    // WHAT: POST with duplicate name returns 400 with error message
    // WHY:  This tests the FULL exception handling chain:
    //       Controller → Service → NameException
    //       → GlobalExceptionHandler → 400 response
    //       If any link breaks, this test fails.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn400_whenNameAlreadyExists() throws Exception {
        MedianoDTO dto = new MedianoDTO("Carlos", 120, "carlos@test.com");
        String json = objectMapper.writeValueAsString(dto);

        // First request — should succeed
        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());

        // Second request with SAME name — should fail
        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                // isBadRequest() = HTTP 400
                .andExpect(status().isBadRequest())
                // content().string() checks the raw response body string
                // GlobalExceptionHandler returns the exception message directly
                .andExpect(content().string("El mediano ya existe"));
    }


    // ── TEST 4 ───────────────────────────────────────────────
    // WHAT: POST with blank name returns 400
    // WHY:  Tests Bean Validation (@NotBlank on MedianoDTO.nombre).
    //       Validation happens BEFORE the service is called.
    //       If validation is misconfigured, this catches it.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn400_whenNameIsBlank() throws Exception {
        // MedianoDTO with empty string name — violates @NotBlank
        String json = """
                {
                    "nombre": "",
                    "altura": 120,
                    "email": "test@test.com"
                }
                """;
        // We write raw JSON here instead of using MedianoDTO because
        // the record would not compile with an empty string if it were validated
        // at construction — this forces the validation to happen server-side.

        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                // jsonPath checks a field inside a JSON response body
                // "$.nombre" = the "nombre" key at the root of the JSON object
                // .exists() = this key must be present (it's the validation error)
                .andExpect(jsonPath("$.nombre").exists());
    }


    // ── TEST 5 ───────────────────────────────────────────────
    // WHAT: POST with invalid email returns 400
    // WHY:  Tests @Email validation on the DTO.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn400_whenEmailIsInvalid() throws Exception {
        String json = """
                {
                    "nombre": "Carlos",
                    "altura": 120,
                    "email": "not-an-email"
                }
                """;

        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                // The GlobalExceptionHandler returns a map of field → error message
                // "$.email" checks that the "email" key has a validation error
                .andExpect(jsonPath("$.email").exists());
    }


    // ── TEST 6 ───────────────────────────────────────────────
    // WHAT: POST with height below minimum (100) returns 400
    // WHY:  Tests @Min(100) validation on altura field.
    //       Height of 50 is below the allowed range.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn400_whenHeightIsTooLow() throws Exception {
        String json = """
                {
                    "nombre": "Carlos",
                    "altura": 50,
                    "email": "carlos@test.com"
                }
                """;

        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.altura").exists());
    }


    // ── TEST 7 ───────────────────────────────────────────────
    // WHAT: POST with height above maximum (140) returns 400
    // WHY:  Tests @Max(140) validation. 200 is too tall.
    //       Together with test 6, this covers both boundaries.
    // ─────────────────────────────────────────────────────────
    @Test
    void addMediano_shouldReturn400_whenHeightIsTooHigh() throws Exception {
        String json = """
                {
                    "nombre": "Carlos",
                    "altura": 200,
                    "email": "carlos@test.com"
                }
                """;

        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.altura").exists());
    }


    // ── TEST 8 ───────────────────────────────────────────────
    // WHAT: GET /filtrado/{nombre} returns the mediano when it exists
    // WHY:  Tests the search-by-name endpoint end to end.
    //       Verifies that after creating a mediano, it can be found.
    //       This is a "round trip" test: create → retrieve.
    // ─────────────────────────────────────────────────────────
    @Test
    void filtrado_shouldReturnMediano_whenNameExists() throws Exception {
        // First create a mediano
        MedianoDTO dto = new MedianoDTO("Laura", 115, "laura@test.com");
        mockMvc.perform(post("/api/medianos/")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());

        // Then search for it by name
        mockMvc.perform(get("/api/medianos/filtrado/Laura"))
                .andExpect(status().isOk())
                // jsonPath("$.name") = the "name" field of the returned Mediano object
                // .value("Laura") = it must equal "Laura"
                .andExpect(jsonPath("$.name").value("Laura"))
                .andExpect(jsonPath("$.height").value(115));
    }


    // ── TEST 9 ───────────────────────────────────────────────
    // WHAT: GET /filtrado/{nombre} returns 200 with null body
    //       when name doesn't exist
    // WHY:  The current implementation does .orElse(null).
    //       This is actually a bug (should be 404), but we test
    //       the CURRENT behavior to document it. If someone fixes
    //       it to return 404, this test will break and remind them
    //       to update the test too.
    //       DOCUMENTING KNOWN BUGS IN TESTS is a pro-level practice.
    // ─────────────────────────────────────────────────────────
    @Test
    void filtrado_shouldReturn200WithNull_whenNameDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/medianos/filtrado/NoExiste"))
                .andExpect(status().isOk());
        // Note: we don't assert the body here because Spring serializes
        // null as empty body — this behavior is acceptable to document
    }
}