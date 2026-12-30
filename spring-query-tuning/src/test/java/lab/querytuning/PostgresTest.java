package lab.querytuning;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** 실제 PostgreSQL을 띄우고 docker compose 와 같은 SQL 파일로 스키마를 만든다. */
@SpringBootTest
abstract class PostgresTest {

    static final boolean FULL_DATA = Boolean.getBoolean("fullData");

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withCopyFileToContainer(MountableFile.forHostPath("db/01-schema.sql"),
                    "/docker-entrypoint-initdb.d/01-schema.sql")
            .withCopyFileToContainer(MountableFile.forHostPath("db/02-seed-procedure.sql"),
                    "/docker-entrypoint-initdb.d/02-seed-procedure.sql");

    static {
        POSTGRES.start();
    }

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void seedOnce() {
        if (jdbc.queryForObject("SELECT count(*) FROM booking", Integer.class) > 0) {
            return;
        }
        if (FULL_DATA) {
            jdbc.execute("CALL seed_demo(1000, 1200)");
        } else {
            jdbc.execute("CALL seed_demo(60, 150)");
        }
        EdgeCases.insert(jdbc);
    }
}
