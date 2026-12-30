package lab.querytuning;

public enum Strategy {
    /** 개선 전: 목록을 구한 뒤 사람마다 상세 쿼리를 다시 부른다. */
    N_PLUS_ONE("n-plus-one"),
    /** 중간 단계: 쿼리는 하나로 합쳤지만 무거운 뷰를 두 번 조인한다. */
    SINGLE_QUERY("single-query"),
    /** 개선 후: 단일 쿼리 + 뷰를 MATERIALIZED CTE 로 한 번만 계산한다. */
    MATERIALIZED("materialized");

    private final String path;

    Strategy(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }

    static Strategy fromPath(String path) {
        for (Strategy strategy : values()) {
            if (strategy.path.equals(path)) {
                return strategy;
            }
        }
        throw new IllegalArgumentException("없는 방식입니다: " + path);
    }
}
