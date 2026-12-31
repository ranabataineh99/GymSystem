package e2e;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Journeys through the API")
class ApiJourneyTest extends AppTestBase {
    @Test
    @DisplayName("Renewal creates a new subscription and keeps the old debt")
    void renewal() throws Exception {
        int plan = plan("Month", 100, 1);
        for (LocalDate start : List.of(today, today.minusDays(90))) {
            boolean running = start.equals(today);
            int member = member(running ? "Active" : "Expired", running ? "0790000001" : "0790000002");
            enroll(member, plan, start, 5);
            JsonNode old = subscriptions(member).get(0);
            LocalDate next = running ? LocalDate.parse(old.get("endDate").asText()).plusDays(1) : today;

            assertFalse(enroll(member, plan, next, 1).get("ok").asBoolean(), "wrong initial payment");
            assertEquals(1, subscriptions(member).size());

            assertTrue(enroll(member, plan, next, 5).get("ok").asBoolean());
            List<JsonNode> subs = subscriptions(member);
            assertEquals(2, subs.size());
            assertEquals(next.toString(), subs.get(1).get("startDate").asText());
            assertEquals(95, subs.get(1).get("remaining").asDouble());
            for (String field : List.of("endDate", "finalPrice", "paid", "remaining")) {
                assertEquals(old.get(field), subs.get(0).get(field), field);
            }
            assertTrue(get("/api/subscriptions/" + subs.get(1).get("id").asInt() + "/schedule").size() > 1);
            assertEquals(old.get("remaining").asDouble() + 95,
                    get("/api/members/" + member + "/details").get("remaining").asDouble());

            LocalDate after = LocalDate.parse(subs.get(1).get("endDate").asText()).plusDays(1);
            if (!running) { // the new subscription starts today, so it may be renewed once
                assertTrue(enroll(member, plan, after, 5).get("ok").asBoolean());
                after = LocalDate.parse(subscriptions(member).get(2).get("endDate").asText()).plusDays(1);
            }
            JsonNode again = enroll(member, plan, after, 5);
            assertFalse(again.get("ok").asBoolean(), "only one renewal may be waiting");
            assertTrue(again.get("message").asText().contains("already has an active subscription"));
        }
    }

    @Test
    @DisplayName("Section 14: discount, 5%, installments, late fee cap and refund")
    void section14() throws Exception {
        Map<String, Object> promo = Map.of("name", "Season", "type", "PERCENTAGE", "value", 25, "active", true,
                "startDate", today.toString(), "endDate", today.plusDays(5).toString());
        ok(post("/api/promotions", promo));
        int plan = plan("Quarter", 100, 3);

        int late = member("Late", "0790000011");
        ok(enrollStudent(late, plan, today.minusDays(70), 3.75));
        JsonNode sub = subscriptions(late).get(0);
        assertEquals(75, sub.get("finalPrice").asDouble()); // 25% offer beats the 20% student discount
        assertEquals(3.75, sub.get("paid").asDouble());
        double total = 0;
        double fees = 0;
        for (JsonNode i : get("/api/subscriptions/" + sub.get("id").asInt() + "/schedule")) {
            total += i.get("amount").asDouble();
            fees += i.get("lateFee").asDouble();
        }
        assertEquals(75, total, 0.001);
        assertEquals(30, fees, 0.001);

        int promoId = get("/api/promotions").get(0).get("id").asInt();
        var changed = new java.util.HashMap<>(promo);
        changed.put("id", promoId);
        changed.put("value", 50);
        ok(post("/api/promotions", changed));
        assertEquals(75, subscriptions(late).get(0).get("finalPrice").asDouble(), "old price is kept");

        for (JsonNode fee : get("/api/late-fees")) {
            assertEquals("0790000011", fee.get("phone").asText());
            ok(post("/api/late-fees/" + fee.get("id").asInt() + "/pay", Map.of()));
        }
        assertEquals(0, get("/api/members/" + late + "/details").get("unpaidLateFees").asDouble());

        ok(post("/api/promotions", Map.of("id", promoId, "name", "Season", "type", "PERCENTAGE", "value", 25,
                "active", true, "startDate", today.toString(), "endDate", today.plusDays(5).toString())));
        int refunded = member("Refund", "0790000012");
        ok(enrollStudent(refunded, plan, today, 3.75));
        int subId = subscriptions(refunded).get(0).get("id").asInt();
        ok(post("/api/subscriptions/" + subId + "/cancel", Map.of("date", today.toString())));
        JsonNode details = get("/api/members/" + refunded + "/details");
        assertEquals(3.75, details.get("cancellations").get(0).get("refundAmount").asDouble());
        assertEquals(1, details.get("subscriptions").size(), "the record is kept");
    }
}
