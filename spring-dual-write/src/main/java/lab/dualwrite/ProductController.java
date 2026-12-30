package lab.dualwrite;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProductController {

    private final DualWriter writer;
    private final Reconciler reconciler;

    public ProductController(DualWriter writer, Reconciler reconciler) {
        this.writer = writer;
        this.reconciler = reconciler;
    }

    /** 개선 전. 비교용이다. */
    @PostMapping("/api/products/separately")
    public void saveSeparately(@RequestBody Product product) {
        writer.saveSeparately(product);
    }

    @PostMapping("/api/products/together")
    public void saveTogether(@RequestBody Product product) {
        writer.saveTogether(product);
    }

    @GetMapping("/api/mismatches")
    public List<Reconciler.Mismatch> mismatches() {
        return reconciler.findMismatches();
    }
}
