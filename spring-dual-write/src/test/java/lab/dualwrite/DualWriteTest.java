package lab.dualwrite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 한쪽 저장이나 커밋이 실패할 때 두 DB에 무엇이 남는지 확인한다. */
class DualWriteTest extends TwoDatabasesTest {

    private static final Product PEN = new Product(1, "볼펜", 1500, "검정");
    private static final Product NO_NOTE = new Product(2, "공책", 3000, null);

    @Test
    void 둘_다_성공하면_같은_값이_남는다() {
        writer.saveTogether(PEN);
        writer.saveTogether(NO_NOTE);
        writer.saveTogether(new Product(1, "볼펜", 1800, "파랑"));

        assertThat(oldTable.findAll()).containsExactly(new Product(1, "볼펜", 1800, "파랑"), NO_NOTE);
        assertThat(reconciler.findMismatches()).isEmpty();
    }

    @Test
    void 묶지_않으면_새_DB가_실패할_때_기존_DB에만_남는다() {
        failNewDbOnPrice(1500);

        assertThatThrownBy(() -> writer.saveSeparately(PEN)).isInstanceOf(DataAccessException.class);

        assertThat(oldTable.findAll()).containsExactly(PEN);
        assertThat(newTable.findAll()).isEmpty();
    }

    @Test
    void 묶으면_새_DB가_실패할_때_둘_다_되돌린다() {
        failNewDbOnPrice(1500);

        assertThatThrownBy(() -> writer.saveTogether(PEN)).isInstanceOf(DataAccessException.class);

        assertThat(oldTable.findAll()).isEmpty();
        assertThat(newTable.findAll()).isEmpty();
    }

    @Test
    void 먼저_하는_커밋이_실패하면_둘_다_되돌린다() {
        // 이 제약은 저장할 때가 아니라 커밋할 때 검사된다
        newDb.execute("ALTER TABLE product ADD CONSTRAINT uq_name UNIQUE (name) DEFERRABLE INITIALLY DEFERRED");
        writer.saveTogether(PEN);

        assertThatThrownBy(() -> writer.saveTogether(new Product(3, "볼펜", 900, null)))
                .isInstanceOf(DataAccessException.class);

        assertThat(oldTable.findAll()).containsExactly(PEN);
        assertThat(newTable.findAll()).containsExactly(PEN);
    }

    /** 한계: 두 커밋 사이에 실패하면 묶어도 어긋난다. 고친 것이 아니라 있는 그대로 재현한다. */
    @Test
    void 두_커밋_사이에_기존_DB_연결이_끊기면_새_DB에만_남고_대조로_찾는다() {
        assertThatThrownBy(() -> writer.inBothTransactions(() -> {
            oldTable.save(PEN);
            newTable.save(PEN);
            killOldDbConnectionAfterFirstCommit();
        })).isInstanceOf(RuntimeException.class);

        assertThat(oldTable.findAll()).isEmpty();
        assertThat(newTable.findAll()).containsExactly(PEN);
        assertThat(reconciler.findMismatches()).containsExactly(new Reconciler.Mismatch(1, null, PEN));
    }

    @Test
    void 새_DB의_컬럼이_NOT_NULL로_바뀌면_빈_메모_저장이_모두_실패한다() {
        writer.saveTogether(NO_NOTE);
        newDb.execute("UPDATE product SET note = '' WHERE note IS NULL");
        // 기본값을 함께 줘도 INSERT가 NULL을 직접 넣으므로 막지 못한다
        newDb.execute("ALTER TABLE product ALTER COLUMN note SET DEFAULT '', ALTER COLUMN note SET NOT NULL");

        assertThatThrownBy(() -> writer.saveTogether(new Product(4, "지우개", 500, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
        writer.saveTogether(PEN);

        // 메모가 있는 상품만 저장된다. 기존 DB는 NULL을 받는데도 함께 되돌아간다
        assertThat(oldTable.findAll()).containsExactly(PEN, NO_NOTE);
        // 바꾸면서 채운 빈 문자열도 기존 DB의 NULL과 다른 값이라 대조에 걸린다
        assertThat(reconciler.findMismatches()).extracting(Reconciler.Mismatch::id).containsExactly(2L);
    }

    @Test
    void 대조는_한쪽에만_있는_행과_값이_다른_행을_모두_찾는다() {
        writer.saveTogether(new Product(10, "같음", 100, null));
        oldTable.save(new Product(11, "기존에만", 100, null));
        newTable.save(new Product(12, "새것에만", 100, null));
        oldTable.save(new Product(13, "값이 다름", 100, null));
        newTable.save(new Product(13, "값이 다름", 200, null));

        assertThat(reconciler.findMismatches()).extracting(Reconciler.Mismatch::id).containsExactly(11L, 12L, 13L);
    }

    @Test
    void 백_번_중_열_번이_실패할_때_어긋난_행을_센다() {
        failNewDbOnPrice(-1);
        // 10번째마다 새 DB가 거절하는 값을 넣는다
        List<Product> products = IntStream.rangeClosed(1, 100)
                .mapToObj(i -> new Product(i, "상품" + i, i % 10 == 0 ? -1 : 1000, null)).toList();

        int separately = countMismatchesAfter(products, writer::saveSeparately);
        oldDb.execute("TRUNCATE TABLE product");
        newDb.execute("TRUNCATE TABLE product");
        int together = countMismatchesAfter(products, writer::saveTogether);

        System.out.printf("측정: 100번 중 10번 실패할 때 어긋난 행 - 따로 저장 %d건, 묶어서 저장 %d건%n", separately, together);
        assertThat(separately).isEqualTo(10);
        assertThat(together).isZero();
    }

    private int countMismatchesAfter(List<Product> products, Consumer<Product> save) {
        for (Product product : products) {
            try {
                save.accept(product);
            } catch (DataAccessException expected) {
                // 실패한 저장이 무엇을 남기는지 보려는 것이므로 계속한다
            }
        }
        return reconciler.findMismatches().size();
    }

    private void failNewDbOnPrice(int price) {
        newDb.execute("ALTER TABLE product ADD CHECK (price <> " + price + ")");
    }

    /** 새 DB 커밋 직후, 기존 DB 커밋 직전에 MySQL 연결을 실제로 끊는다. */
    private void killOldDbConnectionAfterFirstCommit() {
        // 트랜잭션 안에서 부르므로 저장에 쓴 것과 같은 연결의 번호가 나온다
        Long connectionId = oldDb.queryForObject("SELECT CONNECTION_ID()", Long.class);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try (var other = MYSQL.createConnection(""); var statement = other.createStatement()) {
                    statement.execute("KILL " + connectionId);
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            }
        });
    }
}
