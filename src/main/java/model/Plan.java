package model;

public class Plan {
    private final String name;
    private final double price;
    private final int durationMonths;

    public Plan(String name, double price, int durationMonths) {
        this.name = name;
        this.price = price;
        this.durationMonths = durationMonths;
    }

    public String getName() { return name; }
    public double getPrice() { return price; }
    public int getDurationMonths() { return durationMonths; }
}
