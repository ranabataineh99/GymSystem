package repository;

import model.Promotion;
import service.PromotionService.Applied;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class PromotionRepository {

    public List<Promotion> findAll(Connection c) throws SQLException {
        List<Promotion> list = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM promotions ORDER BY id DESC")) {
            while (rs.next()) {
                list.add(new Promotion(rs.getInt("id"), rs.getString("name"), rs.getString("description"),
                        Promotion.Type.valueOf(rs.getString("type")), rs.getDouble("value"),
                        LocalDate.parse(rs.getString("start_date")), LocalDate.parse(rs.getString("end_date")),
                        rs.getInt("active") == 1));
            }
        }
        return list;
    }

    /** id 0 inserts; any other id updates that promotion. */
    public void save(Connection c, Promotion p) throws SQLException {
        String sql = p.id() == 0
                ? "INSERT INTO promotions(name, description, type, value, start_date, end_date, active) VALUES (?,?,?,?,?,?,?)"
                : "UPDATE promotions SET name=?, description=?, type=?, value=?, start_date=?, end_date=?, active=? WHERE id=?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, p.name().trim());
            ps.setString(2, p.description());
            ps.setString(3, p.type().name());
            ps.setDouble(4, p.value());
            ps.setString(5, p.startDate().toString());
            ps.setString(6, p.endDate().toString());
            ps.setInt(7, p.active() ? 1 : 0);
            if (p.id() != 0) ps.setInt(8, p.id());
            if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Discount not found");
        }
    }

    /** Removes the promotion. Old subscriptions keep their copied name and amount. */
    public void delete(Connection c, int id) throws SQLException {
        boolean previous = c.getAutoCommit();
        c.setAutoCommit(false);
        try (PreparedStatement unlink = c.prepareStatement(
                     "UPDATE subscription_discounts SET promotion_id = NULL WHERE promotion_id = ?");
             PreparedStatement remove = c.prepareStatement("DELETE FROM promotions WHERE id = ?")) {
            unlink.setInt(1, id);
            unlink.executeUpdate();
            remove.setInt(1, id);
            if (remove.executeUpdate() != 1) throw new IllegalArgumentException("Discount not found");
            c.commit();
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(previous);
        }
    }

    /** Copies the discount as it is now, so later edits never change old subscriptions. */
    public void saveSnapshot(Connection c, int subscriptionId, Applied a) throws SQLException {
        if (a.amount() <= 0) return;
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO subscription_discounts(subscription_id, promotion_id, source, name, type, value, amount) VALUES (?,?,?,?,?,?,?)")) {
            ps.setInt(1, subscriptionId);
            ps.setObject(2, a.promotionId());
            ps.setString(3, a.source());
            ps.setString(4, a.name());
            ps.setString(5, a.type());
            ps.setDouble(6, a.value());
            ps.setDouble(7, a.amount());
            ps.executeUpdate();
        }
    }
}
