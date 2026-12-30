package lab.dualwrite;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** old = 지금 쓰는 DB(MySQL), new = 옮겨 갈 DB(PostgreSQL) */
@Configuration
public class DbConfig {

    @Bean
    @ConfigurationProperties("lab.old-db")
    HikariDataSource oldDataSource() {
        return new HikariDataSource();
    }

    @Bean
    @ConfigurationProperties("lab.new-db")
    HikariDataSource newDataSource() {
        return new HikariDataSource();
    }

    @Bean
    ProductTable oldTable(DataSource oldDataSource) {
        return new ProductTable(oldDataSource, ProductTable.MYSQL_UPSERT);
    }

    @Bean
    ProductTable newTable(DataSource newDataSource) {
        return new ProductTable(newDataSource, ProductTable.POSTGRES_UPSERT);
    }

    @Bean
    TransactionTemplate oldTx(DataSource oldDataSource) {
        return new TransactionTemplate(new JdbcTransactionManager(oldDataSource));
    }

    @Bean
    TransactionTemplate newTx(DataSource newDataSource) {
        return new TransactionTemplate(new JdbcTransactionManager(newDataSource));
    }
}
