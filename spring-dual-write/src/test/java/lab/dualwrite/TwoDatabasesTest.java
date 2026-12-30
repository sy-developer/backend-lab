package lab.dualwrite;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.MountableFile;

/** 실제 MySQL과 PostgreSQL을 띄우고 docker compose 와 같은 SQL 파일로 테이블을 만든다. */
@SpringBootTest
abstract class TwoDatabasesTest {

    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withCommand("--performance-schema=OFF", "--innodb-buffer-pool-size=64M")
            .withCopyFileToContainer(MountableFile.forHostPath("db/old/schema.sql"),
                    "/docker-entrypoint-initdb.d/schema.sql");

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withCopyFileToContainer(MountableFile.forHostPath("db/new/schema.sql"),
                    "/docker-entrypoint-initdb.d/schema.sql");

    static {
        Startables.deepStart(MYSQL, POSTGRES).join();
    }

    @DynamicPropertySource
    static void connect(DynamicPropertyRegistry registry) {
        registry.add("lab.old-db.jdbc-url", MYSQL::getJdbcUrl);
        registry.add("lab.old-db.username", MYSQL::getUsername);
        registry.add("lab.old-db.password", MYSQL::getPassword);
        registry.add("lab.new-db.jdbc-url", POSTGRES::getJdbcUrl);
        registry.add("lab.new-db.username", POSTGRES::getUsername);
        registry.add("lab.new-db.password", POSTGRES::getPassword);
    }

    @Autowired
    DualWriter writer;
    @Autowired
    Reconciler reconciler;
    @Autowired
    ProductTable oldTable;
    @Autowired
    ProductTable newTable;

    JdbcTemplate oldDb;
    JdbcTemplate newDb;

    @Autowired
    void jdbc(DataSource oldDataSource, DataSource newDataSource) {
        oldDb = new JdbcTemplate(oldDataSource);
        newDb = new JdbcTemplate(newDataSource);
    }

    /** 테스트가 바꾼 제약까지 되돌리려고 새 DB의 테이블은 다시 만든다. */
    @BeforeEach
    void reset() throws Exception {
        oldDb.execute("TRUNCATE TABLE product");
        newDb.execute("DROP TABLE product");
        newDb.execute(Files.readString(Path.of("db/new/schema.sql")));
    }
}
