package lab.dualwrite;

/** 상품 한 건. note(메모)는 비어 있을 수 있다. */
public record Product(long id, String name, int price, String note) {
}
