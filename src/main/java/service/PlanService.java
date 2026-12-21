package service;

import model.Plan;
import java.util.ArrayList;
import java.util.List;

public class PlanService {
    private final List<Plan> plans = new ArrayList<>();

    public String addPlan(String name, double price, int durationMonths) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Plan name is required");
        }
        if (price <= 0) {
            throw new IllegalArgumentException("Price must be greater than 0");
        }
        if (durationMonths < 1 || durationMonths > 12) {
            throw new IllegalArgumentException("Duration must be between 1 and 12 months");
        }
        plans.add(new Plan(name.trim(), price, durationMonths));
        return "Plan added successfully";
    }
}
