package service;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Requirement #6: Plan Service Tests")
class PlanServiceTest {

    private PlanService service;

    @BeforeEach
    void setUp() {
        service = new PlanService();
    }

    @Test
    @Tag("EP")
    void addValidPlan() {
        assertEquals("Plan added successfully", service.addPlan("Gold", 50.0, 6));
    }

    @Test
    @Tag("EP")
    void addNullNameThrows() {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.addPlan(null, 50.0, 6));
        assertEquals("Plan name is required", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("EP")
    @ValueSource(strings = {"", "   "})
    void addBlankNameThrows(String badName) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.addPlan(badName, 50.0, 6));
        assertEquals("Plan name is required", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("BVA")
    @ValueSource(doubles = {-10.0, 0.0})
    void addInvalidPriceThrows(double badPrice) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.addPlan("Gold", badPrice, 6));
        assertEquals("Price must be greater than 0", ex.getMessage());
    }

    @Test
    @Tag("BVA")
    void addMinimumValidPrice() {
        assertEquals("Plan added successfully", service.addPlan("Gold", 0.01, 6));
    }

    @ParameterizedTest
    @Tag("BVA")
    @ValueSource(ints = {-2, 0, 13, 18})
    void addInvalidDurationThrows(int badDuration) {
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.addPlan("Gold", 50.0, badDuration));
        assertEquals("Duration must be between 1 and 12 months", ex.getMessage());
    }

    @ParameterizedTest
    @Tag("BVA")
    @ValueSource(ints = {1, 12})
    void addBoundaryValidDurations(int validDuration) {
        assertEquals("Plan added successfully", service.addPlan("Gold", 50.0, validDuration));
    }
}
