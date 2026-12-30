CREATE TABLE product (
    id    BIGINT PRIMARY KEY,
    name  VARCHAR(100) NOT NULL,
    price INT          NOT NULL,
    note  VARCHAR(200) NULL
) CHARACTER SET utf8mb4;
