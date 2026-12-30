package lab.dualwrite;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 두 DB를 모두 읽어 서로 다른 행을 찾는다. 찾기만 하고 고치지는 않는다. */
@Service
public class Reconciler {

    /** 한쪽에 행이 없으면 그쪽은 null 이다. */
    public record Mismatch(long id, Product inOld, Product inNew) {
    }

    private final ProductTable oldTable;
    private final ProductTable newTable;

    public Reconciler(ProductTable oldTable, ProductTable newTable) {
        this.oldTable = oldTable;
        this.newTable = newTable;
    }

    public List<Mismatch> findMismatches() {
        Map<Long, Product> inOld = byId(oldTable);
        Map<Long, Product> inNew = byId(newTable);

        var ids = new TreeSet<>(inOld.keySet());
        ids.addAll(inNew.keySet());

        List<Mismatch> mismatches = new ArrayList<>();
        for (long id : ids) {
            if (!Objects.equals(inOld.get(id), inNew.get(id))) {
                mismatches.add(new Mismatch(id, inOld.get(id), inNew.get(id)));
            }
        }
        return mismatches;
    }

    private static Map<Long, Product> byId(ProductTable table) {
        return table.findAll().stream().collect(Collectors.toMap(Product::id, Function.identity()));
    }
}
