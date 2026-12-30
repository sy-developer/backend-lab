package lab.dualwrite;

import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** DB 한 곳의 product 테이블. 두 DB는 「있으면 고치고 없으면 넣는」 문법만 다르다. */
public class ProductTable {

    static final String MYSQL_UPSERT = """
            INSERT INTO product (id, name, price, note) VALUES (:id, :name, :price, :note) AS new
            ON DUPLICATE KEY UPDATE name = new.name, price = new.price, note = new.note""";

    static final String POSTGRES_UPSERT = """
            INSERT INTO product (id, name, price, note) VALUES (:id, :name, :price, :note)
            ON CONFLICT (id) DO UPDATE SET name = excluded.name, price = excluded.price, note = excluded.note""";

    private final JdbcClient jdbc;
    private final String upsert;

    public ProductTable(DataSource dataSource, String upsert) {
        this.jdbc = JdbcClient.create(dataSource);
        this.upsert = upsert;
    }

    public void save(Product product) {
        jdbc.sql(upsert).paramSource(product).update();
    }

    public List<Product> findAll() {
        return jdbc.sql("SELECT id, name, price, note FROM product ORDER BY id").query(Product.class).list();
    }
}
