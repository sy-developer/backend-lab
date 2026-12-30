package lab.dualwrite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** 함께 쓰면 저장 한 번이 얼마나 느려지는지 잰다. 시간은 PC마다 달라서 합격 기준으로 쓰지 않는다. */
class WriteCostTest extends TwoDatabasesTest {

    private static final int COUNT = 500;

    @Test
    void 저장_한_번에_걸리는_시간을_잰다() {
        medianMicros(oldTable::save);           // 처음 도는 느린 구간은 버린다
        medianMicros(writer::saveTogether);

        long oldOnly = medianMicros(oldTable::save);
        long together = medianMicros(writer::saveTogether);

        System.out.printf("측정: 저장 %d번의 중앙값 - 기존 DB만 %.2fms, 두 DB 묶어서 %.2fms%n",
                COUNT, oldOnly / 1000.0, together / 1000.0);
        assertThat(oldTable.findAll()).hasSize(COUNT);
    }

    private static long medianMicros(Consumer<Product> save) {
        long[] micros = new long[COUNT];
        for (int i = 0; i < COUNT; i++) {
            long start = System.nanoTime();
            save.accept(new Product(i, "상품" + i, (int) (start % 10_000), null));
            micros[i] = (System.nanoTime() - start) / 1000;
        }
        Arrays.sort(micros);
        return micros[COUNT / 2];
    }
}
