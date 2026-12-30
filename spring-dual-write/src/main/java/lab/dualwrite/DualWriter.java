package lab.dualwrite;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DualWriter {

    private final ProductTable oldTable;
    private final ProductTable newTable;
    private final TransactionTemplate oldTx;
    private final TransactionTemplate newTx;

    public DualWriter(ProductTable oldTable, ProductTable newTable,
            TransactionTemplate oldTx, TransactionTemplate newTx) {
        this.oldTable = oldTable;
        this.newTable = newTable;
        this.oldTx = oldTx;
        this.newTx = newTx;
    }

    /** 개선 전. 두 저장이 따로 확정되므로 뒤쪽이 실패하면 앞쪽만 남는다. 비교용이다. */
    public void saveSeparately(Product product) {
        oldTable.save(product);
        newTable.save(product);
    }

    /** 개선 후. 어느 쪽 저장이 실패해도 둘 다 되돌린다. */
    public void saveTogether(Product product) {
        inBothTransactions(() -> {
            oldTable.save(product);
            newTable.save(product);
        });
    }

    /**
     * 안쪽(new)이 먼저 커밋되고 바깥쪽(old)이 나중에 커밋된다.
     * 안쪽 커밋이 실패하면 예외가 바깥으로 나가 old도 되돌아간다.
     * 안쪽 커밋이 끝난 뒤 바깥쪽 커밋이 실패하면 new에만 남는다. 이 틈은 Reconciler로 찾는다.
     */
    void inBothTransactions(Runnable work) {
        oldTx.executeWithoutResult(old -> newTx.executeWithoutResult(inner -> work.run()));
    }
}
